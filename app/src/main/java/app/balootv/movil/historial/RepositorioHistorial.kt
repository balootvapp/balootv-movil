package app.balootv.movil.historial

import app.balootv.movil.datos.HistorialDao
import app.balootv.movil.datos.OperacionPendienteDao
import app.balootv.movil.datos.entidades.HistorialEntidad
import app.balootv.movil.dominio.EntradaHistorial
import app.balootv.movil.dominio.Episodio
import app.balootv.movil.dominio.Operacion
import app.balootv.movil.dominio.QuitarDelHistorial
import app.balootv.movil.dominio.QuitarVisto
import app.balootv.movil.dominio.SinConexion
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.tmdb.RepositorioTitulos
import app.balootv.movil.trakt.ColaEscrituras
import app.balootv.movil.trakt.ProgramadorSubida
import app.balootv.movil.trakt.TraktApi
import app.balootv.movil.trakt.cuerpo
import app.balootv.movil.trakt.dto.TraktHistoryItemDto
import app.balootv.movil.trakt.resolver
import app.balootv.movil.trakt.tituloMinimo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton

/** Todo lo que se ha marcado como visto en Trakt, para la pantalla de Historial. */
interface RepositorioHistorial {
    /** Lo guardado, de lo más reciente a lo más antiguo. */
    fun entradas(): Flow<List<EntradaHistorial>>

    /**
     * Sin nada guardado, todas las páginas de `sync/history`; si no, solo desde lo más reciente guardado, sin repetir
     * lo que ya está. Sin red lanza [SinConexion] y se queda lo guardado.
     */
    suspend fun actualizar()

    /** Saca esa vez del historial al momento y encola quitarla de Trakt. */
    suspend fun quitar(id: Long)
}

@Singleton
class RepositorioHistorialRoom @Inject constructor(
    private val api: TraktApi,
    private val titulos: RepositorioTitulos,
    private val dao: HistorialDao,
    private val operaciones: OperacionPendienteDao,
    private val cola: ColaEscrituras,
    private val subida: ProgramadorSubida,
) : RepositorioHistorial {

    private val pidiendo = Mutex()

    override fun entradas(): Flow<List<EntradaHistorial>> = dao.observar().map { filas -> filas.mapNotNull { it.aEntrada() } }

    override suspend fun actualizar() = pidiendo.withLock {
        // Con margen: lo que sube tarde con su fecha (la cola sin red, la tele) también entra; `porId` evita repetir.
        val desde = dao.masReciente()?.let { Instant.ofEpochMilli(it).minus(MARGEN).toString() }
        val items = try {
            buildList<TraktHistoryItemDto> {
                var pagina = 1
                do {
                    val respuesta = api.getHistorial(pagina, desde = desde)
                    addAll(respuesta.cuerpo())
                    val paginas = respuesta.headers()[PAGINAS]?.toIntOrNull() ?: 1
                    pagina++
                } while (pagina <= paginas)
            }
        } catch (e: IOException) {
            throw e as? SinConexion ?: SinConexion(e)
        }
        // Lo que espera en la cola para quitarse de Trakt aún sale en Trakt: no vuelve.
        val pendientes = operaciones.todas().mapNotNull { Operacion.desdeJson(it.json) }
        val porQuitar = pendientes.mapNotNull { (it as? QuitarDelHistorial)?.idHistorial }.toSet()
        val desmarcados = pendientes.filterIsInstance<QuitarVisto>().map { it.tipo to it.tmdbId }.toSet()
        val nuevos = items.filter { it.id != null && it.id !in porQuitar && dao.porId(it.id) == null }
        val minimos = nuevos.mapNotNull { item -> tituloMinimo(item.movie, item.show)?.let { item to it } }
            .filter { (_, minimo) -> minimo.tipo to minimo.ids.tmdb !in desmarcados }
        val fichas = titulos.resolver(minimos.map { it.second })
        dao.insertar(
            minimos.mapNotNull { (item, minimo) ->
                val ficha = fichas[minimo.clave] ?: minimo
                aEntidad(item, ficha.copy(ids = ficha.ids.copy(trakt = minimo.ids.trakt ?: ficha.ids.trakt)))
            },
        )
    }

    override suspend fun quitar(id: Long) {
        val fila = dao.porId(id) ?: return
        dao.borrar(id)
        cola.encolar(QuitarDelHistorial(Tipo.valueOf(fila.tipo), fila.tmdbId ?: 0, id))
        subida.programar()
    }

    private fun aEntidad(item: TraktHistoryItemDto, titulo: Titulo): HistorialEntidad? {
        val vistoEn = instante(item.watchedAt) ?: return null
        val episodio = item.episode
        if (titulo.tipo == Tipo.SERIE && (episodio?.season == null || episodio.number == null)) return null
        return HistorialEntidad(
            id = item.id ?: return null,
            tipo = titulo.tipo.name,
            tmdbId = titulo.ids.tmdb,
            traktId = titulo.ids.trakt,
            tituloJson = json.encodeToString(Titulo.serializer(), titulo),
            temporada = episodio?.season,
            numero = episodio?.number,
            nombreEpisodio = episodio?.title,
            vistoEn = vistoEn.toEpochMilli(),
        )
    }

    private fun HistorialEntidad.aEntrada(): EntradaHistorial? {
        val titulo = try {
            json.decodeFromString(Titulo.serializer(), tituloJson)
        } catch (_: SerializationException) {
            return null
        } catch (_: IllegalArgumentException) {
            return null
        }
        val episodio = if (temporada != null && numero != null) Episodio(temporada, numero, nombreEpisodio, null) else null
        return EntradaHistorial(id, titulo, episodio, Instant.ofEpochMilli(vistoEn))
    }

    private fun instante(texto: String?): Instant? =
        try {
            texto?.let(Instant::parse)
        } catch (_: DateTimeParseException) {
            null
        }

    private companion object {
        const val PAGINAS = "X-Pagination-Page-Count"
        val MARGEN: Duration = Duration.ofDays(14)
        val json = Json { ignoreUnknownKeys = true }
    }
}
