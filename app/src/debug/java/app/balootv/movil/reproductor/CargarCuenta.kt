package app.balootv.movil.reproductor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import app.balootv.cerebro.servicio.Servicio
import app.balootv.movil.trakt.Cifrador
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Base64
import javax.inject.Named

/**
 * Solo en la debug: mete las claves de servicio y las fuentes de este PC en la app, para probar con
 * cuentas reales sin teclearlas. Lo llama una herramienta de desarrollo, que nunca
 * imprime las claves. Solo lo puede llamar adb (permiso `DUMP`). `datos`: un JSON en base64 con `claves` ({id: clave}),
 * `orden` (ids), `rota` (un id: su clave se guarda rota a propósito), `como007` (un id: deja solo ese servicio con el
 * formato antiguo) y `fuentes` (texto). Después hay que cerrar la app (`am force-stop`) para que lo lea.
 */
class CargarCuenta : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencias {
        fun clave(): ClaveServicio
        fun fuentes(): AlmacenFuentes
        fun cifrador(): Cifrador
        @Named("torbox") fun datos(): DataStore<Preferences>
    }

    override fun onReceive(contexto: Context, intent: Intent) {
        val json = runCatching { JSONObject(String(Base64.getDecoder().decode(intent.getStringExtra("datos")!!))) }.getOrNull()
            ?: run { Log.w(ETIQUETA, "Faltan los datos"); return }
        val d = EntryPointAccessors.fromApplication(contexto, Dependencias::class.java)
        val fin = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val claves = json.optJSONObject("claves")
                val porId = { id: String -> Servicio.entries.firstOrNull { it.id == id } }
                val rota = porId(json.optString("rota"))
                val como007 = porId(json.optString("como007"))
                val orden = json.optString("orden").split(',').mapNotNull { porId(it.trim()) }
                // Se empieza de cero: ningún servicio.
                d.datos().edit { p -> p.asMap().keys.filter { it.name.startsWith("clave_cifrada") || it.name in setOf("orden", "servicio") }.forEach { p.remove(it) } }
                if (como007 != null) {
                    val clave = claves?.optString(como007.id).orEmpty()
                    d.datos().edit { p ->
                        p[stringPreferencesKey("servicio")] = como007.id
                        p[stringPreferencesKey("clave_cifrada")] = Base64.getEncoder().encodeToString(d.cifrador().cifrar(clave))
                    }
                } else {
                    d.clave().cargar()
                    // `solo`: únicamente los servicios de `orden` (para probar que los demás no compiten).
                    val cuales = if (json.optBoolean("solo")) orden else (orden + Servicio.entries).distinct()
                    for (s in cuales) {
                        val clave = claves?.optString(s.id)?.takeIf { it.isNotBlank() } ?: continue
                        d.clave().guardar(s, if (s == rota) clave.reversed() + "x" else clave)
                    }
                }
                json.optString("fuentes").takeIf { it.isNotBlank() }?.let { d.fuentes().guardar(it) }
                Log.i(ETIQUETA, "Cuenta cargada: ${if (como007 != null) "formato antiguo, ${como007.id}" else d.clave().actuales().orden.joinToString { it.id }}")
            } finally {
                fin.finish()
            }
        }
    }

    private companion object {
        const val ETIQUETA = "CargarCuenta"
    }
}
