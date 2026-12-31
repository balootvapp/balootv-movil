package app.balootv.movil.estrenos

import app.balootv.cerebro.idioma.enUnaRegion
import app.balootv.cerebro.idioma.regionDeAhora
import app.balootv.cerebro.idioma.segunRegion
import app.balootv.movil.datos.EstrenosCacheDao
import app.balootv.movil.datos.entidades.EstrenosCacheEntidad
import app.balootv.movil.dominio.Ideas
import app.balootv.movil.dominio.Periodo
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.dominio.SerieEstrenos
import app.balootv.movil.dominio.SinConexion
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Los números de TMDB de las series que se han dejado de seguir (`SeriesSinSeguir`). */
fun interface NoSeguidas {
    fun numeros(): Flow<Set<Int>>
}

/** Los estrenos de las series que se siguen, para la fila de temporada nueva de Ideas, los episodios de la semana y los próximos estrenos. */
interface RepositorioEstrenos {
    /** Lo guardado, sin las que se han dejado de seguir; vacío si nunca se pidió. */
    fun series(): Flow<List<SerieEstrenos>>

    /** Cuándo se pidió lo guardado; null si nunca, o si no se sabe. */
    fun pedidoEn(): Flow<Instant?> = flowOf(null)

    /** Pide si lo guardado es de otro día de Madrid (o no hay nada); sin red lanza [SinConexion] y se queda lo guardado. */
    suspend fun refrescarSiToca()
}

@Singleton
class RepositorioEstrenosRoom @Inject constructor(
    private val fuente: FuenteEstrenos,
    private val dao: EstrenosCacheDao,
    private val reloj: Reloj,
    private val noSeguidas: NoSeguidas,
) : RepositorioEstrenos {

    // Avisos e Ideas pueden pedirlo a la vez al abrir la app: una sola petición.
    private val pidiendo = Mutex()

    override fun series(): Flow<List<SerieEstrenos>> = segunRegion { dao.leer(EstrenosCacheEntidad.id(it)) }.map { entidad ->
        entidad?.let { descodificar(it.json) }.orEmpty()
    }.combine(noSeguidas.numeros()) { series, fuera -> if (fuera.isEmpty()) series else series.filterNot { it.titulo.ids.tmdb in fuera } }

    override fun pedidoEn(): Flow<Instant?> = segunRegion { dao.leer(EstrenosCacheEntidad.id(it)) }.map { e -> e?.let { Instant.ofEpochMilli(it.pedidoEn) } }

    override suspend fun refrescarSiToca() = pidiendo.withLock { enUnaRegion { siToca() } }

    private suspend fun siToca() {
        val id = EstrenosCacheEntidad.id(regionDeAhora())
        val pedidoEn = dao.leer(id).first()?.let { Instant.ofEpochMilli(it.pedidoEn) }
        if (!Ideas.hayQueRefrescar(reloj.ahora(), pedidoEn, Periodo.DIA)) return
        val series = fuente.recoger()
        dao.guardar(EstrenosCacheEntidad(id, json.encodeToString(LISTA, series), pedidoEn = reloj.ahora().toEpochMilli()))
    }

    private fun descodificar(texto: String): List<SerieEstrenos>? =
        try {
            json.decodeFromString(LISTA, texto)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        val LISTA = ListSerializer(SerieEstrenos.serializer())
    }
}
