package app.balootv.movil.reproductor

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import app.balootv.cerebro.servicio.ClaveEnUso
import app.balootv.cerebro.servicio.Servicio
import app.balootv.cerebro.servicio.ServiciosEnUso
import app.balootv.movil.trakt.Cifrador
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import java.util.Base64
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * Los servicios del usuario (TorBox, Real-Debrid, Premiumize, AllDebrid) con su clave, en el orden de prioridad que elige
 *: los que pone en la bienvenida o en Ajustes. Cada clave va cifrada con el Keystore como la sesión de
 * Trakt (`clave_cifrada_<servicio>`); el orden, en claro (no es secreto). Todo en el almacén de siempre (`torbox`).
 * La app no trae ninguna. Nunca se enseña ni se registra.
 *
 * Quien viene de una versión con un solo servicio (`servicio` y `clave_cifrada`; sin servicio, TorBox) queda con ese único servicio, primero: en
 * una sola escritura se copia lo cifrado a su sitio nuevo y se quita lo viejo, así que un corte no pierde nada.
 */
@Singleton
class ClaveServicio @Inject constructor(
    @Named("torbox") private val datos: DataStore<Preferences>,
    private val cifrador: Cifrador,
) {
    private val _servicios = MutableStateFlow(ServiciosEnUso())
    val servicios: StateFlow<ServiciosEnUso> = _servicios.asStateFlow()

    /** Si hay algún servicio con clave, para la bienvenida y para explicar por qué no se reproduce; nunca la clave. */
    private val _hay = MutableStateFlow(false)
    val hay: StateFlow<Boolean> = _hay.asStateFlow()

    fun actuales(): ServiciosEnUso = _servicios.value

    /** El primero de la lista (o ninguno), para los textos que nombran un solo servicio. */
    fun actual(): ClaveEnUso = _servicios.value.primero ?: ClaveEnUso()

    val hayClave: Boolean get() = _servicios.value.vinculado

    /**
     * Al arrancar la app. Una clave que no se puede descifrar (Keystore borrado) se olvida: hay que escribirla otra
     * vez. Lo guardado no se toca por eso.
     */
    suspend fun cargar() {
        var p = datos.data.catch { emit(emptyPreferences()) }.first()
        if (ORDEN !in p && VIEJA in p) {
            val viejas = p
            p = runCatching {
                datos.edit { e ->
                    val servicio = Servicio.deId(e[VIEJO_SERVICIO])
                    e[VIEJA]?.let { e[claveDe(servicio)] = it }
                    e[ORDEN] = servicio.id
                    e.remove(VIEJA)
                    e.remove(VIEJO_SERVICIO)
                }
            }.getOrElse {
                // No se pudo escribir (disco lleno…): se usa lo de antes tal cual y se migra en el próximo arranque.
                val servicio = Servicio.deId(viejas[VIEJO_SERVICIO])
                viejas.toMutablePreferences().apply {
                    viejas[VIEJA]?.let { this[claveDe(servicio)] = it }
                    this[ORDEN] = servicio.id
                }
            }
        }
        val claves = Servicio.entries.mapNotNull { s ->
            p[claveDe(s)]?.let { g -> runCatching { cifrador.descifrar(Base64.getDecoder().decode(g)) }.getOrNull() }?.let { s to it }
        }.toMap()
        poner(ServiciosEnUso.leer(p[ORDEN], claves))
    }

    /** Pone [servicio] con su [clave] (si es nuevo, al final; si ya estaba, en su puesto); vacía o null, lo quita. */
    suspend fun guardar(servicio: Servicio, clave: String?) {
        val nuevos = _servicios.value.con(servicio, clave)
        datos.edit { p ->
            val limpia = nuevos.clave(servicio)
            if (limpia == null) p.remove(claveDe(servicio))
            else p[claveDe(servicio)] = Base64.getEncoder().encodeToString(cifrador.cifrar(limpia))
            p[ORDEN] = ServiciosEnUso.escribir(nuevos)
        }
        poner(nuevos)
    }

    suspend fun quitar(servicio: Servicio) = guardar(servicio, null)

    /** [servicio] un puesto arriba ([paso] = -1) o abajo (+1). */
    suspend fun mover(servicio: Servicio, paso: Int) {
        val nuevos = _servicios.value.mover(servicio, paso)
        datos.edit { it[ORDEN] = ServiciosEnUso.escribir(nuevos) }
        poner(nuevos)
    }

    private fun poner(nuevos: ServiciosEnUso) {
        _servicios.value = nuevos
        _hay.value = nuevos.vinculado
    }

    private companion object {
        /** El formato antiguo: la clave del único servicio y cuál era. Solo se leen para pasarlos a lo nuevo. */
        val VIEJA = stringPreferencesKey("clave_cifrada")
        val VIEJO_SERVICIO = stringPreferencesKey("servicio")
        val ORDEN = stringPreferencesKey("orden")
        fun claveDe(s: Servicio) = stringPreferencesKey("clave_cifrada_${s.id}")
    }
}
