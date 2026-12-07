package app.balootv.movil.trakt

import app.balootv.movil.datos.IdeasCacheDao
import app.balootv.movil.datos.OperacionPendienteDao
import app.balootv.movil.datos.ApuntadoDao
import app.balootv.movil.datos.entidades.IdeasCacheEntidad
import app.balootv.movil.dominio.EntradaIdeas
import app.balootv.movil.dominio.FilaIdeas
import app.balootv.movil.dominio.FiltroIdeas
import app.balootv.movil.dominio.Guardado
import app.balootv.movil.dominio.Ideas
import app.balootv.movil.dominio.Ids
import app.balootv.movil.dominio.Marca
import app.balootv.movil.dominio.MarcarEpisodioVisto
import app.balootv.movil.dominio.MarcarSerieVista
import app.balootv.movil.dominio.MarcarVisto
import app.balootv.movil.dominio.Operacion
import app.balootv.movil.dominio.desmarcadas
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.dominio.Semilla
import app.balootv.movil.dominio.Semillas
import app.balootv.movil.dominio.TemporadaNueva
import app.balootv.movil.dominio.VistoFechado
import app.balootv.movil.estrenos.RepositorioEstrenos
import app.balootv.movil.dominio.SinConexion
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.tmdb.RepositorioTitulos
import app.balootv.movil.trakt.dto.TraktMostWatchedDto
import app.balootv.movil.trakt.dto.TraktMovieDto
import app.balootv.movil.trakt.dto.TraktShowDto
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeParseException
import javax.inject.Inject

/** Las filas de Ideas con un filtro, y cuándo se pidieron a Trakt. */
data class IdeasGuardadas(val filas: List<FilaIdeas>, val guardado: Guardado)

/**
 * Ideas para ver esta noche. Como [RepositorioTrakt]: el `Flow` lee Room y nada más; `refrescar` pide a Trakt (diez
 * GET), resuelve con TMDB lo que puede salir y escribe Room. Lo de la watchlist no se pide: sale de lo
 * guardado (la copia local manda), así que lo que se apunta hoy desaparece de Ideas sin esperar a mañana. Lo que se
 * marca visto en el móvil, igual: se anota en lo guardado y, mientras espera en la cola, cuenta como visto al refrescar.
 */
interface RepositorioIdeas {
    /** null si nunca se ha leído. */
    fun ideas(filtro: FiltroIdeas): Flow<IdeasGuardadas?>

    /** Refresca si lo guardado es de otro día de Madrid (`Ideas.REFRESCO`); sin red lanza [SinConexion]. */
    suspend fun refrescarSiToca()

    suspend fun refrescar()

    /** Las `Titulo.clave` de lo visto según lo guardado (`sync/watched` y lo marcado en el móvil). */
    fun vistos(): Flow<Set<String>>

    /** Lo marcado visto en el móvil sale de Ideas al momento; sin nada guardado, no hace nada. */
    suspend fun anotarVisto(titulo: Titulo)

    /** Lo marcado como no visto en el móvil vuelve a poder salir en Ideas al momento. */
    suspend fun olvidarVisto(titulo: Titulo)
}

class RepositorioIdeasRed @Inject constructor(
    private val api: TraktApi,
    private val titulos: RepositorioTitulos,
    private val dao: IdeasCacheDao,
    private val trakt: RepositorioTrakt,
    private val apuntados: ApuntadoDao,
    private val reloj: Reloj,
    private val operaciones: OperacionPendienteDao,
    private val estrenos: RepositorioEstrenos,
) : RepositorioIdeas {

    /**
     * «Para ti» en el orden del día y la temporada nueva se calculan al leer, con el día de Madrid de ahora: cambian
     * al pasar el día aunque Ideas aún no se haya refrescado (C2, C3).
     */
    override fun ideas(filtro: FiltroIdeas): Flow<IdeasGuardadas?> =
        combine(dao.leer(), enLista(), estrenos.series()) { entidad, enLista, series ->
            entidad ?: return@combine null
            val entrada = descodificar(entidad.json) ?: return@combine null
            val hoy = hoy()
            IdeasGuardadas(
                Ideas.componer(delDia(entrada, hoy).copy(enLista = enLista), filtro, temporadaNueva = TemporadaNueva.calcular(series, hoy)),
                Guardado(Instant.ofEpochMilli(entidad.refrescadaEn), entidad.sinConexion),
            )
        }

    private fun hoy(): LocalDate = reloj.ahora().atZone(MADRID).toLocalDate()

    private fun delDia(entrada: EntradaIdeas, hoy: LocalDate) = entrada.copy(paraTi = Ideas.ordenDelDia(entrada.paraTi, hoy))

    override fun vistos(): Flow<Set<String>> = dao.leer().map { entidad ->
        val entrada = entidad?.let { descodificar(it.json) } ?: return@map emptySet()
        entrada.vistos.mapTo(HashSet()) { "${it.tipo.name}:${it.ids.clave}" }
    }

    override suspend fun anotarVisto(titulo: Titulo) {
        val entidad = dao.leer().first() ?: return
        val entrada = descodificar(entidad.json) ?: return
        val marca = Marca(titulo.tipo, titulo.ids)
        if (marca in entrada.vistos) return
        dao.guardar(entidad.copy(json = json.encodeToString(EntradaIdeas.serializer(), entrada.copy(vistos = entrada.vistos + marca))))
    }

    override suspend fun olvidarVisto(titulo: Titulo) {
        val entidad = dao.leer().first() ?: return
        val entrada = descodificar(entidad.json) ?: return
        val marca = Marca(titulo.tipo, titulo.ids)
        if (marca !in entrada.vistos) return
        dao.guardar(entidad.copy(json = json.encodeToString(EntradaIdeas.serializer(), entrada.copy(vistos = entrada.vistos - marca))))
    }

    override suspend fun refrescarSiToca() {
        val refrescadaEn = dao.leer().first()?.let { Instant.ofEpochMilli(it.refrescadaEn) }
        if (Ideas.hayQueRefrescar(reloj.ahora(), refrescadaEn)) refrescar()
    }

    override suspend fun refrescar() {
        try {
            sinRedEsSinConexion { pedirYGuardar() }
        } catch (e: SinConexion) {
            dao.marcarSinConexion()
            throw e
        }
    }

    private suspend fun pedirYGuardar() = coroutineScope {
        val desmarcadasAhora = desmarcadasEnLaCola()
        val peliculasVistas = async { api.getWatchedMovies().cuerpo() }
        val seriesVistas = async { api.getWatchedShows().cuerpo() }
        val paraTiPeliculas = async { api.getRecommendedMovies().cuerpo() }
        val paraTiSeries = async { api.getRecommendedShows().cuerpo() }
        val semana = async { masVistos("weekly") }
        val mes = async { masVistos("monthly") }

        // «Porque viste»: las semillas del día (C1), las mismas que la tele; la vista más recientemente primero.
        val fechadas = { vistos: List<Pair<Titulo?, String?>> ->
            vistos.mapNotNull { (titulo, cuando) -> VistoFechado(titulo ?: return@mapNotNull null, instante(cuando) ?: return@mapNotNull null) }
        }
        val elegidas = Semillas.elegir(
            fechadas(peliculasVistas.await().map { tituloMinimo(it.movie, null) to it.lastWatchedAt }),
            fechadas(seriesVistas.await().map { tituloMinimo(null, it.show) to it.lastWatchedAt }),
            hoy(),
        )
        val semillas = elegidas.map { titulo ->
            val id = titulo.ids.trakt!!
            async {
                semilla(titulo) {
                    if (titulo.tipo == Tipo.PELICULA) peliculas(api.getRelatedMovies(id).cuerpo()) else series(api.getRelatedShows(id).cuerpo())
                }
            }
        }.mapNotNull { it.await() }

        val minima = EntradaIdeas(
            paraTi = peliculas(paraTiPeliculas.await()) + series(paraTiSeries.await()),
            porqueViste = semillas,
            estaSemana = semana.await(),
            esteMes = mes.await(),
            vistos = (
                peliculasVistas.await().mapNotNull { marca(it.movie, null) } +
                    seriesVistas.await().mapNotNull { marca(null, it.show) } + vistosEnLaCola()
                ).filterNot { "${it.tipo.name}:${it.ids.clave}" in desmarcadasAhora },
            enLista = emptyList(),
        )

        // Solo se piden a TMDB las fichas de lo que puede salir con cualquier filtro, con margen por si luego se
        // apunta algo y entra el siguiente.
        val conLista = delDia(minima, hoy()).copy(enLista = enLista().first())
        val pueden = FiltroIdeas.entries.flatMap { filtro ->
            Ideas.componer(conLista, filtro, Ideas.MAXIMO_POR_FILA + MARGEN).flatMap { it.titulos }
        } + semillas.map { it.titulo }
        val fichas = titulos.resolver(pueden)
        // La ficha de TMDB no trae el id de Trakt: se queda el de Trakt.
        fun Titulo.conFicha() = fichas[clave]?.let { it.copy(ids = it.ids.copy(imdb = it.ids.imdb ?: ids.imdb, trakt = ids.trakt)) } ?: this
        fun List<Titulo>.conFichas() = map { it.conFicha() }
        val entrada = minima.copy(
            paraTi = minima.paraTi.conFichas(),
            porqueViste = minima.porqueViste.map { Semilla(it.titulo.conFicha(), it.relacionados.conFichas()) },
            estaSemana = minima.estaSemana.conFichas(),
            esteMes = minima.esteMes.conFichas(),
        )
        dao.guardar(IdeasCacheEntidad(json = json.encodeToString(EntradaIdeas.serializer(), entrada), refrescadaEn = reloj.ahora().toEpochMilli(), sinConexion = false))
    }

    /** Lo más visto de Trakt en el periodo: películas y luego series, cada una en su orden. */
    private suspend fun masVistos(periodo: String): List<Titulo> = coroutineScope {
        val peliculas = async { api.getMostWatched(Tipo.PELICULA.trakt, periodo).cuerpo() }
        val series = async { api.getMostWatched(Tipo.SERIE.trakt, periodo).cuerpo() }
        (peliculas.await() + series.await()).mapNotNull(TraktMostWatchedDto::titulo)
    }

    /** La semilla con sus relacionados; si Trakt ya no tiene el título (404), sin «Porque viste» de esa clase. */
    private suspend fun semilla(titulo: Titulo, relacionados: suspend () -> List<Titulo>): Semilla? {
        val lista = try {
            relacionados()
        } catch (_: HttpException) {
            return null
        }
        return Semilla(titulo, lista)
    }

    /**
     * La watchlist de Trakt, lo apuntado en el móvil que aún no ha subido y lo que está en «Seguir viendo» (una
     * película a medias no es una idea: ya sale en Inicio).
     */
    private fun enLista(): Flow<List<Marca>> =
        combine(trakt.pendientes(), apuntados.pendientes(), trakt.inicio()) { pendientes, locales, inicio ->
            pendientes.map { Marca(it.titulo.tipo, it.titulo.ids) } +
                locales.map { Marca(it.tipo, Ids(it.tmdbId)) } +
                inicio?.enCurso.orEmpty().map { Marca(it.titulo.tipo, it.titulo.ids) }
        }

    /** Lo marcado como no visto en el móvil que aún no ha subido: Trakt todavía lo da por visto. */
    private suspend fun desmarcadasEnLaCola(): Set<String> =
        desmarcadas(operaciones.todas().mapNotNull { Operacion.desdeJson(it.json) })

    /** Lo marcado visto en el móvil que aún no ha subido: Trakt todavía no lo da por visto. */
    private suspend fun vistosEnLaCola(): List<Marca> = operaciones.todas().mapNotNull { fila ->
        when (val operacion = Operacion.desdeJson(fila.json)) {
            is MarcarVisto, is MarcarSerieVista, is MarcarEpisodioVisto -> Marca(operacion.tipo, Ids(operacion.tmdbId))
            else -> null
        }
    }

    private fun peliculas(lista: List<TraktMovieDto>) = lista.mapNotNull { tituloMinimo(it, null) }

    private fun series(lista: List<TraktShowDto>) = lista.mapNotNull { tituloMinimo(null, it) }

    private fun marca(pelicula: TraktMovieDto?, serie: TraktShowDto?): Marca? =
        tituloMinimo(pelicula, serie)?.let { Marca(it.tipo, it.ids) }

    private fun descodificar(texto: String): EntradaIdeas? =
        try {
            json.decodeFromString(EntradaIdeas.serializer(), texto)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    private inline fun <T> sinRedEsSinConexion(bloque: () -> T): T =
        try {
            bloque()
        } catch (e: SinConexion) {
            throw e
        } catch (e: IOException) {
            throw SinConexion(e)
        }

    private fun instante(texto: String?): Instant? =
        try {
            texto?.let(Instant::parse)
        } catch (_: DateTimeParseException) {
            null
        }

    private companion object {
        const val MARGEN = 4
        val json = Json { ignoreUnknownKeys = true }
        val MADRID: ZoneId = ZoneId.of("Europe/Madrid")
    }
}

private fun TraktMostWatchedDto.titulo(): Titulo? = tituloMinimo(movie, show)
