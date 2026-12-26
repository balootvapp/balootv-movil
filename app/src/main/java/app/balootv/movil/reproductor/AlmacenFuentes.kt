package app.balootv.movil.reproductor

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import app.balootv.cerebro.addons.FuentesPegadas
import app.balootv.cerebro.addons.NombreGuardado
import app.balootv.cerebro.addons.PlantillaFuente
import app.balootv.cerebro.reproduccion.RespuestaManifiesto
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
 * Las fuentes que ha pegado el usuario, tal cual (con `{torbox}`, `{realdebrid}`, `{premiumize}` o `{alldebrid}` si lo llevaban), en orden. La app no trae ninguna.
 * Van cifradas como la clave del servicio: una dirección pegada puede llevar la clave dentro. Junto a ellas, e igual
 * de cifrados, sus nombres ([nombres]): el del manifiesto de cada una, pedido una vez, y el que le ponga el usuario.
 */
@Singleton
class AlmacenFuentes @Inject constructor(
    @Named("torbox") private val datos: DataStore<Preferences>,
    private val cifrador: Cifrador,
) {
    private val _plantillas = MutableStateFlow<List<String>>(emptyList())
    val plantillas: StateFlow<List<String>> = _plantillas.asStateFlow()

    private val _nombres = MutableStateFlow<Map<String, NombreGuardado>>(emptyMap())
    /** El nombre de cada fuente, por su dirección tal como se pegó. */
    val nombres: StateFlow<Map<String, NombreGuardado>> = _nombres.asStateFlow()

    /** Las de ahora, para el motor (que no puede esperar a DataStore). */
    fun actuales(): List<String> = _plantillas.value

    /** Al arrancar la app. Si no se puede descifrar (Keystore borrado), se olvidan: hay que pegarlas otra vez. */
    suspend fun cargar() {
        val guardadas = datos.data.catch { emit(emptyPreferences()) }.first()[FUENTES] ?: return
        val texto = runCatching { cifrador.descifrar(Base64.getDecoder().decode(guardadas)) }.getOrNull().orEmpty()
        _plantillas.value = PlantillaFuente.leerLista(texto)
        val nombres = datos.data.catch { emit(emptyPreferences()) }.first()[NOMBRES]
            ?.let { n -> runCatching { cifrador.descifrar(Base64.getDecoder().decode(n)) }.getOrNull() }
        _nombres.value = FuentesPegadas.soloDe(FuentesPegadas.leerNombres(nombres), _plantillas.value)
    }

    /** Guarda lo pegado: una dirección por línea; vacío, las quita todas. Devuelve las que han quedado. */
    suspend fun guardar(texto: String): List<String> {
        val lista = PlantillaFuente.leerLista(texto)
        // Al quitar una fuente se olvida su nombre.
        val nombres = FuentesPegadas.soloDe(_nombres.value, lista)
        datos.edit { p ->
            if (lista.isEmpty()) p.remove(FUENTES)
            else p[FUENTES] = Base64.getEncoder().encodeToString(cifrador.cifrar(lista.joinToString("\n")))
            escribirNombres(p, nombres)
        }
        _plantillas.value = lista
        _nombres.value = nombres
        return lista
    }

    /** Añade las direcciones de [texto] (una por línea) al final de las que hay. */
    suspend fun anadir(texto: String): List<String> = guardar(FuentesPegadas.texto(FuentesPegadas.anadir(_plantillas.value, texto)))

    /** Quita [plantilla] entera, con su nombre: deja de preguntarse en todos sus servicios. */
    suspend fun quitar(plantilla: String): List<String> = guardar(FuentesPegadas.texto(FuentesPegadas.quitar(_plantillas.value, plantilla)))

    /** Pone lo [escrito] como nombre de [plantilla]; vacío o igual que el [original], vuelve al suyo. */
    suspend fun nombrar(plantilla: String, escrito: String, original: String) {
        if (plantilla !in _plantillas.value) return
        ponerNombres(FuentesPegadas.conPropio(_nombres.value, plantilla, escrito, original))
    }

    /**
     * Pide con [pedir] el manifiesto de las fuentes de las que aún no se sabe el nombre y lo guarda. Una vez por
     * fuente: la que ya lo tiene no se vuelve a preguntar, y la que responde sin nombre, no antes de una semana.
     * [pedir] bloquea, así que se llama fuera del hilo principal.
     */
    suspend fun pedirNombres(servicios: ServiciosEnUso, pedir: (String) -> RespuestaManifiesto) {
        for ((plantilla, manifiesto) in FuentesPegadas.porPedir(_plantillas.value, servicios, _nombres.value)) {
            val respuesta = runCatching { pedir(manifiesto) }.getOrNull()
            if (plantilla in _plantillas.value) ponerNombres(FuentesPegadas.trasPedir(_nombres.value, plantilla, respuesta))
        }
    }

    private suspend fun ponerNombres(nombres: Map<String, NombreGuardado>) {
        if (nombres == _nombres.value) return
        datos.edit { escribirNombres(it, nombres) }
        _nombres.value = nombres
    }

    private fun escribirNombres(p: androidx.datastore.preferences.core.MutablePreferences, nombres: Map<String, NombreGuardado>) {
        if (nombres.isEmpty()) p.remove(NOMBRES)
        else p[NOMBRES] = Base64.getEncoder().encodeToString(cifrador.cifrar(FuentesPegadas.codificarNombres(nombres)))
    }

    private companion object {
        val FUENTES = stringPreferencesKey("fuentes_cifradas")
        val NOMBRES = stringPreferencesKey("fuentes_nombres_cifrados")
    }
}
