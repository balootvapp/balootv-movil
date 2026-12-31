package app.balootv.movil.simkl

import app.balootv.movil.datos.InicioCacheDao
import app.balootv.movil.datos.entidades.InicioCacheEntidad
import app.balootv.movil.dominio.HistorialCuenta
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.dominio.Titulo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.time.Duration
import java.time.Instant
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

    /** Los episodios vistos de [serie], solo cuando cambian (null si no hay nada guardado). */
    fun episodios(serie: Titulo): Flow<Set<Pair<Int, Int>>?> =
        historial().map { it?.let { h -> VistosDeSimklGuardados.episodios(h, serie) } }.distinctUntilChanged().flowOn(Dispatchers.Default)

    suspend fun leer(): HistorialCuenta? = historial().first()

    suspend fun guardar(historial: HistorialCuenta) = escribir(HISTORIAL, json.encodeToString(HistorialCuenta.serializer(), historial))

    /** Si lo guardado tiene más de un día: una serie vista entera deja de estarlo al emitirse otro episodio, sin que la cuenta cambie. */
    suspend fun deAyer(): Boolean =
        dao.leer(HISTORIAL).first()?.let { Duration.between(Instant.ofEpochMilli(it.guardadoEn), reloj.ahora()) >= UN_DIA } ?: false

    /**
     * Quita [titulo] de lo guardado (marcado aquí como no visto): lo que se vuelva a leer antes de bajarlo otra vez de la
     * cuenta ya no lo da por visto. No cambia cuándo se bajó.
     */
    suspend fun olvidar(titulo: Titulo) {
        val fila = dao.leer(HISTORIAL).first() ?: return
        val antes = leer(HistorialCuenta.serializer(), fila.json) ?: return
        val quedan = antes.vistos.filterNot { it.es(titulo) }
        if (quedan.size == antes.vistos.size) return
        dao.guardar(fila.copy(json = json.encodeToString(HistorialCuenta.serializer(), antes.copy(vistos = quedan))))
    }

    /** Quita de lo guardado esos [episodios] de [serie] (marcados aquí como no vistos), con los números de la cuenta. No cambia cuándo se bajó. */
    suspend fun olvidarEpisodios(serie: Titulo, episodios: Collection<Pair<Int, Int>>) {
        val fila = dao.leer(HISTORIAL).first() ?: return
        val antes = leer(HistorialCuenta.serializer(), fila.json) ?: return
        val fuera = episodios.toSet()
        val despues = antes.vistos.map { v ->
            if (!v.es(serie)) return@map v
            val quedan = v.episodios.mapValues { (t, numeros) -> numeros.filterNot { (t to it) in fuera } }.filterValues { it.isNotEmpty() }
            v.copy(episodios = quedan, recientes = v.recientes.filterNot { (it.temporada to it.numero) in fuera }, entera = false)
        }
        if (despues != antes.vistos) dao.guardar(fila.copy(json = json.encodeToString(HistorialCuenta.serializer(), antes.copy(vistos = despues))))
    }

    /** Da lo guardado por viejo ([deAyer]), para que se baje otra vez aunque la cuenta no haya cambiado. */
    suspend fun volverABajar() {
        dao.leer(HISTORIAL).first()?.let { dao.guardar(it.copy(guardadoEn = 0)) }
    }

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
        private val UN_DIA: Duration = Duration.ofDays(1)
        private val LISTA = ListSerializer(String.serializer())
        private val json = Json { ignoreUnknownKeys = true }

        fun marca(clave: String, temporada: Int, numero: Int) = "$clave|$temporada|$numero"
    }
}
