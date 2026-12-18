package app.balootv.movil.simkl

import app.balootv.movil.datos.InicioCacheDao
import app.balootv.movil.datos.entidades.InicioCacheEntidad
import app.balootv.movil.dominio.HistorialCuenta
import app.balootv.movil.dominio.Reloj
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import javax.inject.Inject

/**
 * Lo visto en SIMKL, guardado en la caché de Inicio (se vacía al cambiar de cuenta, `CachesDeCuenta`): de aquí salen
 * el siguiente episodio de «Seguir viendo» y las ideas del Inicio. También las series cuyo siguiente se quitó de
 * «Seguir viendo» (SIMKL no sabe ocultar), con el episodio visto entonces: vuelven cuando se ve otro.
 */
class HistorialGuardado @Inject constructor(private val dao: InicioCacheDao, private val reloj: Reloj) {

    fun historial(): Flow<HistorialCuenta?> = dao.leer(HISTORIAL).map { e -> e?.let { leer(HistorialCuenta.serializer(), it.json) } }

    /** La huella de lo visto (null si no hay nada guardado), solo cuando cambia. */
    fun huella(): Flow<String?> = historial().map { it?.huella }.distinctUntilChanged()

    suspend fun leer(): HistorialCuenta? = historial().first()

    suspend fun guardar(historial: HistorialCuenta) = escribir(HISTORIAL, json.encodeToString(HistorialCuenta.serializer(), historial))

    /** Las marcas `clave|temporada|número` de los siguientes quitados de «Seguir viendo». */
    suspend fun quitados(): Set<String> =
        dao.leer(QUITADOS).first()?.let { leer(LISTA, it.json) }.orEmpty().toSet()

    suspend fun quitar(marca: String) = fijarQuitados(quitados() + marca)

    /** Deja solo [marcas] (las que siguen sirviendo: la serie no se ha visto más desde que se quitó). */
    suspend fun fijarQuitados(marcas: Set<String>) = escribir(QUITADOS, json.encodeToString(LISTA, marcas.sorted()))

    private suspend fun escribir(clave: String, texto: String) =
        dao.guardar(InicioCacheEntidad(clave, texto, reloj.ahora().toEpochMilli(), sinConexion = false))

    private fun <T> leer(serializador: kotlinx.serialization.KSerializer<T>, texto: String): T? =
        try {
            json.decodeFromString(serializador, texto)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    companion object {
        private const val HISTORIAL = "simkl_historial"
        private const val QUITADOS = "simkl_siguientes_quitados"
        private val LISTA = ListSerializer(String.serializer())
        private val json = Json { ignoreUnknownKeys = true }

        fun marca(clave: String, temporada: Int, numero: Int) = "$clave|$temporada|$numero"
    }
}
