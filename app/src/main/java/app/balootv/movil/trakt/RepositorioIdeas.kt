package app.balootv.movil.trakt

import app.balootv.cerebro.idioma.RegionContenido
import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.cerebro.idioma.enUnaRegion
import app.balootv.cerebro.idioma.regionDeAhora
import app.balootv.cerebro.idioma.segunRegion
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.datos.IdeasCacheDao
import app.balootv.movil.datos.OperacionPendienteDao
import app.balootv.movil.datos.ApuntadoDao
import app.balootv.movil.datos.entidades.IdeasCacheEntidad
import app.balootv.movil.dominio.EntradaIdeas
import app.balootv.movil.dominio.FilaIdeas
import app.balootv.movil.dominio.FiltroIdeas
import app.balootv.movil.dominio.Guardado
import app.balootv.movil.dominio.HistorialCuenta
import app.balootv.movil.dominio.IdeasSinTrakt
import app.balootv.movil.dominio.Servicio
import app.balootv.movil.simkl.HistorialGuardado
import app.balootv.movil.dominio.Ideas
import app.balootv.movil.dominio.Ids
import app.balootv.movil.dominio.Marca
import app.balootv.movil.dominio.MarcarEpisodioVisto
import app.balootv.movil.dominio.MarcarEpisodiosVistos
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
import app.balootv.cerebro.inicio.IdeasDeLoVisto
import app.balootv.movil.dominio.VistoCuenta
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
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

    /**
     * Refresca si lo guardado es de otro día de Madrid (`Ideas.REFRESCO`) o, sin Trakt, si cambió lo visto en la cuenta
     * ([huellaVistos]); sin red lanza [SinConexion].
     */
    suspend fun refrescarSiToca()

    /** Sin Trakt (SIMKL), la huella de lo visto en la cuenta: cuando cambia, las ideas se rehacen. Con Trakt, null. */
    fun huellaVistos(): Flow<String?> = kotlinx.coroutines.flow.flowOf(null)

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
    private val cuenta: EstadoCuenta,
    private val historial: HistorialGuardado,
) : RepositorioIdeas {

    /**
     * «Para ti» en el orden del día y la temporada nueva se calculan al leer, con el día de Madrid de ahora: cambian
     * al pasar el día aunque Ideas aún no se haya refrescado (C2, C3).
     */
    override fun ideas(filtro: FiltroIdeas): Flow<IdeasGuardadas?> =
        combine(leer(), enCurso(), estrenos.series()) { entidad, enCurso, series ->
            entidad ?: return@combine null
            val entrada = descodificar(entidad.json) ?: return@combine null
            val hoy = hoy()
            IdeasGuardadas(
                Ideas.componer(conEnCurso(delDia(entrada, hoy), enCurso), filtro, temporadaNueva = TemporadaNueva.calcular(series, hoy)),
                Guardado(Instant.ofEpochMilli(entidad.refrescadaEn), entidad.sinConexion),
            )
        }

    /** Lo guardado en la región de ahora. */
    private fun leer(): Flow<IdeasCacheEntidad?> = segunRegion { dao.leer(IdeasCacheEntidad.id(it)) }

    private fun hoy(): LocalDate = reloj.ahora().atZone(ZONA).toLocalDate()

    // Sin Trakt (las ideas llevan huella), por el id de TMDB, como se hicieron.
    private fun delDia(entrada: EntradaIdeas, hoy: LocalDate) =
        entrada.copy(paraTi = Ideas.ordenDelDia(entrada.paraTi, hoy, if (entrada.huella != null) Ids::tmdb else Ids::trakt))

    override fun vistos(): Flow<Set<String>> = leer().map { entidad ->
        val entrada = entidad?.let { descodificar(it.json) } ?: return@map emptySet()
        entrada.vistos.mapTo(HashSet()) { "${it.tipo.name}:${it.ids.clave}" }
    }

    override suspend fun anotarVisto(titulo: Titulo) = RegionContenido.TODAS.forEach { anotarVisto(titulo, it) }

    private suspend fun anotarVisto(titulo: Titulo, region: RegionContenido) {
        val entidad = dao.leer(IdeasCacheEntidad.id(region)).first() ?: return
        val entrada = descodificar(entidad.json) ?: return
        val marca = Marca(titulo.tipo, titulo.ids)
        if (marca in entrada.vistos) return
        dao.guardar(entidad.copy(json = json.encodeToString(EntradaIdeas.serializer(), entrada.copy(vistos = entrada.vistos + marca))))
    }

    override suspend fun olvidarVisto(titulo: Titulo) = RegionContenido.TODAS.forEach { olvidarVisto(titulo, it) }

    private suspend fun olvidarVisto(titulo: Titulo, region: RegionContenido) {
        val entidad = dao.leer(IdeasCacheEntidad.id(region)).first() ?: return
        val entrada = descodificar(entidad.json) ?: return
        val marca = Marca(titulo.tipo, titulo.ids)
        if (marca !in entrada.vistos) return
        dao.guardar(entidad.copy(json = json.encodeToString(EntradaIdeas.serializer(), entrada.copy(vistos = entrada.vistos - marca))))
    }

    override fun huellaVistos(): Flow<String?> = historial.huella()

    override suspend fun refrescarSiToca() = enUnaRegion { siToca() }

    private suspend fun siToca() {
        val guardada = leer().first()
        val refrescadaEn = guardada?.let { Instant.ofEpochMilli(it.refrescadaEn) }
        if (cuenta.servicio.first() == Servicio.SIMKL) {
            // Sin lo visto de SIMKL aún (lo baja Inicio), se espera a que llegue: entonces cambia la huella.
            val huella = historial.leer()?.huella ?: return
            val antes = guardada?.let { descodificar(it.json) }?.huella
            if (huella == antes && !Ideas.hayQueRefrescar(reloj.ahora(), refrescadaEn)) return
            refrescar()
            return
        }
        if (Ideas.hayQueRefrescar(reloj.ahora(), refrescadaEn)) refrescar()
    }

    override suspend fun refrescar(): Unit = enUnaRegion {
        try {
            sinRedEsSinConexion {
                if (cuenta.servicio.first() == Servicio.SIMKL) historial.leer()?.let { pedirYGuardarSinTrakt(it) } else pedirYGuardar()
            }
            Unit
        } catch (e: SinConexion) {
            dao.marcarSinConexion(IdeasCacheEntidad.id(regionDeAhora()))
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
        conFichasYGuardar(minima, semillas.map { it.titulo })
    }

    /**
     * Sin Trakt (SIMKL), como la tele con SIMKL (`rehacerSinCuenta`): lo visto en la cuenta (los
     * [IdeasDeLoVisto.A_RESOLVER] más recientes, pasados a TMDB si solo traen IMDb), las semillas del día y «Para ti» con
     * las recomendaciones de TMDB, y lo más visto de Trakt (llamadas públicas; si fallan, de TMDB). Si TMDB no responde
     * a nada, sin red: se queda lo guardado.
     */
    private suspend fun pedirYGuardarSinTrakt(vistas: HistorialCuenta) = coroutineScope {
        val hoy = hoy()
        val desmarcadasAhora = desmarcadasEnLaCola()
        val semana = async { IdeasDeLoVisto.masVisto({ masVistos("weekly") }, { semanaTmdb() }) }
        val mes = async { IdeasDeLoVisto.masVisto({ masVistos("monthly") }, { mesTmdb(hoy) }) }
        val resueltos = IdeasDeLoVisto.resolverRecientes(vistas.vistos, VistoCuenta::vistoEn) { v ->
            val titulo = if (v.tmdb != null) v.titulo() else v.imdb?.let { titulos.porImdb(it) }?.takeIf { it.tipo == v.tipo && it.ids.tmdb != null }
            titulo?.let { VistoFechado(it, v.vistoEn) }
        }
        val semillas = Semillas.elegir(
            resueltos.filter { it.titulo.tipo == Tipo.PELICULA }, resueltos.filter { it.titulo.tipo == Tipo.SERIE }, hoy, Ids::tmdb,
        )
        val deSemillas = semillas.map { s -> async { s to recomendaciones(s) } }
        val deFuentes = IdeasSinTrakt.fuentesParaTi(resueltos, semillas).map { t -> async { recomendaciones(t) } }
        val porqueViste = deSemillas.awaitAll()
        val paraTi = deFuentes.awaitAll()
        if (semana.await().isEmpty() && mes.await().isEmpty() && (porqueViste.map { it.second } + paraTi).all { it == null }) {
            throw SinConexion(IOException(Frases.errores.noResponde("TMDB")))
        }
        val vistos = vistas.vistos.mapNotNull { v -> v.tmdb?.let { Marca(v.tipo, Ids(it)) } } +
            resueltos.map { Marca(it.titulo.tipo, Ids(it.titulo.ids.tmdb)) } + vistosEnLaCola()
        val minima = EntradaIdeas(
            paraTi = IdeasSinTrakt.paraTi(paraTi.map { it.orEmpty() }, porqueViste.map { it.second.orEmpty() }, hoy),
            porqueViste = porqueViste.map { (s, r) -> Semilla(s, r.orEmpty()) },
            estaSemana = semana.await(),
            esteMes = mes.await(),
            vistos = vistos.distinct().filterNot { "${it.tipo.name}:${it.ids.clave}" in desmarcadasAhora },
            enLista = emptyList(),
            huella = vistas.huella,
        )
        conFichasYGuardar(minima, minima.porqueViste.map { it.titulo })
    }

    private suspend fun recomendaciones(t: Titulo): List<Titulo>? {
        val id = t.ids.tmdb ?: return emptyList()
        return titulos.lista("${t.tipo.tmdb}/$id/recommendations", t.tipo, votosMinimos = IdeasSinTrakt.votosRecomendacion(t.tipo))
    }

    private suspend fun semanaTmdb(): List<Titulo> = coroutineScope {
        val p = async { titulos.lista("trending/movie/week", Tipo.PELICULA) }
        val s = async { titulos.lista("trending/tv/week", Tipo.SERIE) }
        p.await().orEmpty() + s.await().orEmpty()
    }

    /** TMDB no tiene lo más visto del mes: las películas populares en el país de la región y las series estrenadas hace poco (la tele). */
    private suspend fun mesTmdb(hoy: LocalDate): List<Titulo> = coroutineScope {
        val p = async { titulos.lista("movie/popular", Tipo.PELICULA, mapOf("region" to regionDeAhora().pais)) }
        val s = async {
            titulos.lista(
                "discover/tv", Tipo.SERIE,
                mapOf(
                    "sort_by" to "popularity.desc", "first_air_date.gte" to hoy.minusDays(90).toString(),
                    "first_air_date.lte" to hoy.toString(), "vote_count.gte" to "50",
                ),
            )
        }
        p.await().orEmpty() + s.await().orEmpty()
    }

    /** Pone las fichas de TMDB a lo que puede salir y lo guarda. */
    private suspend fun conFichasYGuardar(minima: EntradaIdeas, semillas: List<Titulo>) {
        // Solo se piden a TMDB las fichas de lo que puede salir con cualquier filtro, con margen por si luego se
        // apunta algo y entra el siguiente.
        val conLista = conEnCurso(delDia(minima, hoy()), enCurso().first())
        val pueden = FiltroIdeas.entries.flatMap { filtro ->
            Ideas.componer(conLista, filtro, Ideas.MAXIMO_POR_FILA + MARGEN).flatMap { it.titulos }
        } + semillas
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
        dao.guardar(IdeasCacheEntidad(IdeasCacheEntidad.id(regionDeAhora()), json = json.encodeToString(EntradaIdeas.serializer(), entrada), refrescadaEn = reloj.ahora().toEpochMilli(), sinConexion = false))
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
     * Lo que está en «Seguir viendo» (una película a medias no es una idea: ya sale en Inicio). Mi lista, en cambio,
     * no saca nada de las filas: un título apuntado se queda donde estaba.
     */
    private fun enCurso(): Flow<List<Marca>> =
        trakt.inicio().map { inicio -> inicio?.enCurso.orEmpty().map { Marca(it.titulo.tipo, it.titulo.ids) } }

    private fun conEnCurso(entrada: EntradaIdeas, enCurso: List<Marca>) = entrada.copy(vistos = entrada.vistos + enCurso)

    /** Lo marcado como no visto en el móvil que aún no ha subido: Trakt todavía lo da por visto. */
    private suspend fun desmarcadasEnLaCola(): Set<String> =
        desmarcadas(operaciones.todas().mapNotNull { Operacion.desdeJson(it.json) })

    /** Lo marcado visto en el móvil que aún no ha subido: Trakt todavía no lo da por visto. */
    private suspend fun vistosEnLaCola(): List<Marca> = operaciones.todas().mapNotNull { fila ->
        when (val operacion = Operacion.desdeJson(fila.json)) {
            is MarcarVisto, is MarcarSerieVista, is MarcarEpisodioVisto, is MarcarEpisodiosVistos -> Marca(operacion.tipo, Ids(operacion.tmdbId))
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
        val ZONA: ZoneId get() = RegionEnUso.actual.zona
    }
}

private fun TraktMostWatchedDto.titulo(): Titulo? = tituloMinimo(movie, show)
