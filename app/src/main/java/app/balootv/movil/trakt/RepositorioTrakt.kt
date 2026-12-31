package app.balootv.movil.trakt

import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.cerebro.idioma.RegionContenido
import app.balootv.cerebro.idioma.enUnaRegion
import app.balootv.cerebro.idioma.regionDeAhora
import app.balootv.cerebro.idioma.segunRegion
import app.balootv.movil.datos.InicioCacheDao
import app.balootv.movil.datos.OperacionPendienteDao
import app.balootv.movil.datos.entidades.InicioCacheEntidad
import app.balootv.movil.dominio.EnCurso
import app.balootv.movil.dominio.Episodio
import app.balootv.movil.dominio.EpisodioSemana
import app.balootv.movil.dominio.EpisodioVisto
import app.balootv.movil.dominio.Guardado
import app.balootv.movil.dominio.Ids
import app.balootv.movil.dominio.Inicio
import app.balootv.movil.dominio.ListaPersonal
import app.balootv.movil.dominio.DevolverSerie
import app.balootv.movil.dominio.Operacion
import app.balootv.movil.dominio.desmarcadas
import app.balootv.movil.dominio.Pendiente
import app.balootv.movil.dominio.QuitarDeSeguirViendo
import app.balootv.movil.dominio.RecienVisto
import app.balootv.movil.dominio.RecienVistos
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.dominio.SiguienteEpisodio
import app.balootv.movil.dominio.SinConexion
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.dominio.Visto
import app.balootv.movil.dominio.VistoHasta
import app.balootv.movil.dominio.sinSuperadas
import app.balootv.movil.dominio.superadaPor
import app.balootv.movil.tmdb.RepositorioTitulos
import app.balootv.movil.trakt.dto.TraktEpisodeDto
import app.balootv.movil.trakt.dto.TraktMovieDto
import app.balootv.movil.trakt.dto.TraktShowDto
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lo que se lee de Trakt. **Diseño único:** los `Flow` leen Room y nada más; los `refrescar*` piden a Trakt,
 * resuelven cada `Titulo` con TMDB y escriben Room. Sin red (o con Trakt caído) lanzan [SinConexion] y dejan lo
 * guardado marcado `sinConexion`, con su fecha de antes: Inicio y Mi lista nunca salen vacíos por no tener red.
 * Lo quitado de «Seguir viendo» sale de lo guardado al momento y no vuelve al refrescar mientras su borrado espera en
 * la cola: la copia local manda.
 */
interface RepositorioTrakt {
    fun inicio(): Flow<Inicio?>
    suspend fun refrescarInicio()

    /** Quita de «Seguir viendo» lo guardado de esa `Titulo.clave`, sin esperar a Trakt. */
    suspend fun quitarDeSeguirViendo(clave: String)

    /** Quita de «Lo último visto» lo guardado de esa `Titulo.clave` (marcado como no visto), sin esperar a Trakt. */
    suspend fun quitarDeUltimos(clave: String)
    fun pendientes(): Flow<List<Pendiente>>

    /** Cuándo se guardaron las listas y si el último refresco se quedó sin red; null si nunca se han leído. */
    fun listasGuardadas(): Flow<Guardado?>

    /** Las listas propias de Trakt guardadas, con algo dentro; vacío si no hay o nunca se leyeron. */
    fun listasPersonales(): Flow<List<ListaPersonal>> = kotlinx.coroutines.flow.flowOf(emptyList())

    /** Lee la lista de seguimiento y, después, las listas propias (que no estropean la primera si fallan). */
    suspend fun refrescarListas()

    /** Lo que se vuelve a leer cuando algo de la cola ha subido a la cuenta. */
    suspend fun refrescarTrasSubir() = refrescarListas()
}

@Singleton
class RepositorioTraktRed @Inject constructor(
    private val api: TraktApi,
    private val titulos: RepositorioTitulos,
    private val dao: InicioCacheDao,
    private val reloj: Reloj,
    private val operaciones: OperacionPendienteDao,
    private val recien: RecienVistos = RecienVistos(),
) : RepositorioTrakt {

    /**
     * Lo guardado, con lo recién visto en este aparato unido a «Seguir viendo» ([RecienVisto.unir]): al salir del
     * reproductor, la cuenta tarda en dar la pausa y la tarjeta (y lo que queda en la ficha) no debe irse ni quedarse
     * con el punto de antes mientras tanto. Sin las pausas que ya no mandan ([sinSuperadas]).
     */
    override fun inicio(): Flow<Inicio?> = combine(leer(INICIO), recien.puntos) { entidad, recienVistos ->
        val inicio = entidad?.let(::aInicio) ?: return@combine null
        inicio.copy(enCurso = RecienVisto.unir(inicio.enCurso, recienVistos.values, reloj.ahora()).sinSuperadas(inicio.vistoHasta))
    }

    /**
     * Lo guardado de la cuenta tal cual, sin lo recién visto: lo que vuelve a guardar quien refresca encima (SIMKL).
     * Con la unión, lo de este aparato se guardaría como si fuera de la cuenta y no se iría pasado el rato.
     */
    internal suspend fun inicioGuardado(): Inicio? = leer(INICIO).first()?.let(::aInicio)

    /** Lo guardado con [clave] en la región de ahora. */
    private fun leer(clave: String): Flow<InicioCacheEntidad?> = segunRegion { dao.leer(clave + it.enClave) }

    private suspend fun deRegion(clave: String): String = clave + regionDeAhora().enClave

    private fun aInicio(entidad: InicioCacheEntidad): Inicio? {
        val cuerpo = descodificar(CuerpoInicio.serializer(), entidad.json) ?: return null
        return Inicio(cuerpo.enCurso, cuerpo.semana, cuerpo.ultimos, Instant.ofEpochMilli(entidad.guardadoEn), entidad.sinConexion, cuerpo.vistoHasta)
    }

    override fun pendientes(): Flow<List<Pendiente>> = lista(PENDIENTES, Pendiente.serializer())

    override fun listasPersonales(): Flow<List<ListaPersonal>> = lista(LISTAS_PROPIAS, ListaPersonal.serializer())

    override fun listasGuardadas(): Flow<Guardado?> = leer(PENDIENTES).map { entidad ->
        entidad?.let { Guardado(Instant.ofEpochMilli(it.guardadoEn), it.sinConexion) }
    }

    override suspend fun refrescarInicio() = marcandoSinConexion(INICIO) {
        val hoy = reloj.ahora().atZone(ZONA).toLocalDate() // `LocalDate.ofInstant` es de la API 34
        val desde = hoy.atStartOfDay(ZONA).toInstant()
        val hasta = hoy.plusDays(DIAS_SEMANA).atStartOfDay(ZONA).toInstant()
        val ahora = reloj.ahora()
        val (pedido, recientes, ocultas) = coroutineScope {
            // Lo visto en los últimos 60 días, de donde sale el siguiente episodio de cada serie (C8).
            val recientes = async { todasLasPaginas { api.getHistorial(it, desde = ahora.minus(SiguienteEpisodio.VENTANA).toString()) } }
            val ocultas = async { ocultas() }
            val playback = async { api.getPlayback().cuerpo() }
            // Trakt cuenta los días en UTC: desde ayer y uno más cubre los siete días de Madrid, que se filtran después.
            val calendario = async { api.getMyCalendarShows(hoy.minusDays(1).toString(), DIAS_SEMANA.toInt() + 1).cuerpo() }
            val historial = async { api.getHistory().cuerpo() }
            Triple(Triple(playback.await(), calendario.await(), historial.await()), recientes.await(), ocultas.await())
        }
        val (playback, calendario, historial) = pedido

        // Primero con el título mínimo de Trakt; después se cambia por la ficha de TMDB, que tiene la misma clave. De
        // una serie se enseña el episodio más reciente, pero se guardan todas sus entradas (lo que borra «Quitar»).
        val porTitulo = playback.mapNotNull { item ->
            EnCurso(
                minimo(item.movie, item.show) ?: return@mapNotNull null,
                item.episode?.aEpisodio(),
                (item.progress ?: 0f) / 100f,
                instante(item.pausedAt) ?: return@mapNotNull null,
                playbackId = item.id,
            )
        }.sortedByDescending { it.pausadoEn }.groupBy { it.titulo.clave }
        val quitados = quitados()
        val enCola = operaciones.todas().mapNotNull { Operacion.desdeJson(it.json) }
        val desmarcadasAhora = desmarcadas(enCola)
        // Lo que espera en la cola para borrarse no vuelve: sus entradas, o la serie entera si se oculta su progreso. Una
        // serie oculta en Trakt tampoco sale, como en la tele, salvo que se haya devuelto y aún no haya subido.
        val devueltas = enCola.filterIsInstance<DevolverSerie>().map { it.clave }.toSet()
        val fuera = ocultas - devueltas + quitados.filterValues { it.ocultarSerie }.keys
        val semana = calendario.mapNotNull { item ->
            EpisodioSemana(
                minimo(null, item.show) ?: return@mapNotNull null,
                item.episode?.aEpisodio() ?: return@mapNotNull null,
                instante(item.firstAired)?.takeIf { it >= desde && it < hasta } ?: return@mapNotNull null,
            )
        }.sortedBy { it.emision }
        val ultimos = historial.mapNotNull { item ->
            Visto(
                minimo(item.movie, item.show) ?: return@mapNotNull null,
                item.episode?.aEpisodio(),
                instante(item.watchedAt) ?: return@mapNotNull null,
            )
        }.sortedByDescending { it.vistoEn }.distinctBy { it.titulo.clave }
            // Lo marcado como no visto que aún espera en la cola no vuelve al refrescar.
            .filterNot { it.titulo.clave in desmarcadasAhora }
        val vistos = recientes.mapNotNull { item ->
            val episodio = item.episode ?: return@mapNotNull null
            val visto = EpisodioVisto(
                episodio.season ?: return@mapNotNull null,
                episodio.number ?: return@mapNotNull null,
                instante(item.watchedAt) ?: return@mapNotNull null,
                episodio.title,
            )
            (minimo(null, item.show) ?: return@mapNotNull null) to visto
        }.groupBy { it.first.clave }
            .mapNotNull { (_, pares) -> SiguienteEpisodio.semilla(pares.map { it.second }, ahora)?.let { VistoHasta(pares.first().first, it) } }
            .filterNot { it.titulo.clave in desmarcadasAhora || it.titulo.clave in fuera }
            .sortedByDescending { it.episodio.vistoEn }
        val vistoDe = vistos.associate { it.titulo.clave to it.episodio }
        val enCurso = porTitulo.mapNotNull { (clave, todas) ->
            val quitado = quitados[clave]
            if (clave in fuera) return@mapNotNull null
            val entradas = todas.filter { quitado?.cubre(it.playbackId, it.pausadoEn) != true }
            // Una pausa de antes de ver los siguientes no manda; otra de la misma serie puede seguir valiendo.
            entradas.firstOrNull { e -> vistoDe[clave]?.let(e::superadaPor) != true }?.copy(playbackIds = entradas.mapNotNull { it.playbackId })
        }
        val vistoHasta = vistos.take(MAX_SIGUIENTES)

        val fichas = resolver(
            enCurso.map { it.titulo } + semana.map { it.titulo } + ultimos.map { it.titulo } + vistoHasta.map { it.titulo },
        )
        val cuerpo = CuerpoInicio(
            enCurso = enCurso.map { it.copy(titulo = fichas.getValue(it.titulo.clave)) },
            semana = semana.map { it.copy(titulo = fichas.getValue(it.titulo.clave)) },
            ultimos = ultimos.map { it.copy(titulo = fichas.getValue(it.titulo.clave)) },
            vistoHasta = vistoHasta.map { it.copy(titulo = fichas.getValue(it.titulo.clave)) },
        )
        guardar(INICIO, CuerpoInicio.serializer(), cuerpo)
    }

    // Lo a medias y lo visto de donde sale su siguiente: la tarjeta, sea cual sea, se va.
    override suspend fun quitarDeSeguirViendo(clave: String) {
        recien.olvidar(clave)
        RegionContenido.TODAS.forEach { quitarDeSeguirViendo(clave, it) }
    }

    private suspend fun quitarDeSeguirViendo(clave: String, region: RegionContenido) {
        val entidad = dao.leer(INICIO + region.enClave).first() ?: return
        val cuerpo = descodificar(CuerpoInicio.serializer(), entidad.json) ?: return
        if (cuerpo.enCurso.none { it.titulo.clave == clave } && cuerpo.vistoHasta.none { it.titulo.clave == clave }) return
        val sin = CuerpoInicio(
            cuerpo.enCurso.filterNot { it.titulo.clave == clave }, cuerpo.semana, cuerpo.ultimos,
            cuerpo.vistoHasta.filterNot { it.titulo.clave == clave },
        )
        dao.guardar(entidad.copy(json = json.encodeToString(CuerpoInicio.serializer(), sin)))
    }

    override suspend fun quitarDeUltimos(clave: String) {
        recien.olvidarTerminados(clave)
        RegionContenido.TODAS.forEach { quitarDeUltimos(clave, it) }
    }

    private suspend fun quitarDeUltimos(clave: String, region: RegionContenido) {
        val entidad = dao.leer(INICIO + region.enClave).first() ?: return
        val cuerpo = descodificar(CuerpoInicio.serializer(), entidad.json) ?: return
        if (cuerpo.ultimos.none { it.titulo.clave == clave }) return
        val sin = CuerpoInicio(cuerpo.enCurso, cuerpo.semana, cuerpo.ultimos.filterNot { it.titulo.clave == clave }, cuerpo.vistoHasta)
        dao.guardar(entidad.copy(json = json.encodeToString(CuerpoInicio.serializer(), sin)))
    }

    // --- Para SIMKL: guarda lo suyo en los mismos sitios, así Inicio, Mi lista y la ficha lo leen igual ---

    /**
     * «Seguir viendo» de SIMKL: las pausas y lo visto de donde sale el siguiente de cada serie; lo demás de Inicio (esta
     * semana, lo último visto) es de Trakt y queda vacío.
     */
    internal suspend fun guardarInicioDeOtro(enCurso: List<EnCurso>, vistoHasta: List<VistoHasta>) =
        guardar(INICIO, CuerpoInicio.serializer(), CuerpoInicio(enCurso, emptyList(), emptyList(), vistoHasta))

    internal suspend fun guardarPendientesDeOtro(pendientes: List<Pendiente>) =
        guardar(PENDIENTES, ListSerializer(Pendiente.serializer()), pendientes)

    internal suspend fun guardarListasDeOtro(listas: List<ListaPersonal>) =
        guardar(LISTAS_PROPIAS, ListSerializer(ListaPersonal.serializer()), listas)

    /**
     * Lo guardado de Inicio ([inicio]) o de Mi lista sigue valiendo (no ha cambiado nada en el servicio): se queda con la
     * fecha de ahora y sin la marca de «sin conexión». False si no hay nada guardado.
     */
    internal suspend fun sigueValiendo(inicio: Boolean): Boolean {
        val clave = if (inicio) INICIO else PENDIENTES
        val entidad = leer(clave).first() ?: return false
        dao.guardar(entidad.copy(guardadoEn = reloj.ahora().toEpochMilli(), sinConexion = false))
        return true
    }

    /** Sin red con el otro servicio: lo guardado se queda, marcado. */
    internal suspend fun marcarSinConexionDeOtro(inicio: Boolean) {
        dao.marcarSinConexion(deRegion(if (inicio) INICIO else PENDIENTES))
    }

    /** Todas las páginas de una lista de Trakt; cuántas hay va en la cabecera `X-Pagination-Page-Count`. */
    private suspend fun <T> todasLasPaginas(pedir: suspend (pagina: Int) -> Response<List<T>>): List<T> = buildList {
        var pagina = 1
        do {
            val respuesta = pedir(pagina)
            addAll(respuesta.cuerpo())
            val paginas = respuesta.headers()["X-Pagination-Page-Count"]?.toIntOrNull() ?: 1
            pagina++
        } while (pagina <= paginas)
    }

    /**
     * Las series ocultas en Trakt, por `Titulo.clave`: las de su progreso y las abandonadas, que la tele quita de
     * «Seguir viendo». Si Trakt no da una sección, esa no cuenta: no se deja Inicio sin refrescar por esto.
     */
    private suspend fun ocultas(): Set<String> = SECCIONES_OCULTAS.flatMapTo(mutableSetOf()) { seccion ->
        val items = try {
            todasLasPaginas { api.getOcultas(seccion, it) }
        } catch (_: HttpException) {
            emptyList()
        }
        items.mapNotNull { minimo(null, it.show)?.clave }
    }

    /** Los `QuitarDeSeguirViendo` aún en la cola, por `Titulo.clave` (la cola funde los de un mismo título). */
    private suspend fun quitados(): Map<String, QuitarDeSeguirViendo> = operaciones.todas()
        .mapNotNull { Operacion.desdeJson(it.json) as? QuitarDeSeguirViendo }
        .associateBy { it.clave }

    override suspend fun refrescarListas() = marcandoSinConexion(PENDIENTES) {
        val enSeguimiento = coroutineScope {
            val peliculas = async { api.getWatchlist(Tipo.PELICULA.trakt).cuerpo() }
            val series = async { api.getWatchlist(Tipo.SERIE.trakt).cuerpo() }
            peliculas.await() + series.await()
        }
        val pendientes = enSeguimiento.mapNotNull { item ->
            Pendiente(
                minimo(item.movie, item.show) ?: return@mapNotNull null,
                instante(item.listedAt) ?: return@mapNotNull null,
            )
        }.sortedByDescending { it.anadidoEn }

        val fichas = resolver(pendientes.map { it.titulo })
        guardar(
            PENDIENTES,
            ListSerializer(Pendiente.serializer()),
            pendientes.map { it.copy(titulo = fichas.getValue(it.titulo.clave)) },
        )
        refrescarListasPropias()
    }

    /**
     * Las listas propias, después de la de seguimiento: si fallan (sin red, Trakt caído, una lista que ya no existe), se
     * queda lo guardado de antes y Mi lista sigue con lo demás. Solo lecturas.
     */
    private suspend fun refrescarListasPropias() {
        val listas = try {
            sinRedEsSinConexion {
                val todas = ListasPersonales.aPedir(api.getMisListas().cuerpo())
                val elementos = coroutineScope { todas.map { l -> async { l to api.getElementosLista(l.ids!!.trakt!!.toLong()).cuerpo() } }.awaitAll() }
                ListasPersonales.componer(elementos)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            return
        }
        val fichas = resolver(listas.flatMap { it.titulos })
        guardar(LISTAS_PROPIAS, ListSerializer(ListaPersonal.serializer()), ListasPersonales.conFichas(listas, fichas))
    }

    private suspend fun resolver(minimos: List<Titulo>): Map<String, Titulo> = titulos.resolver(minimos)

    private suspend fun <T> guardar(clave: String, serializador: KSerializer<T>, valor: T) {
        dao.guardar(InicioCacheEntidad(deRegion(clave), json.encodeToString(serializador, valor), reloj.ahora().toEpochMilli(), sinConexion = false))
    }

    private fun <T> lista(clave: String, serializador: KSerializer<T>): Flow<List<T>> = leer(clave).map { entidad ->
        entidad?.let { descodificar(ListSerializer(serializador), it.json) }.orEmpty()
    }

    private fun <T> descodificar(serializador: KSerializer<T>, texto: String): T? =
        try {
            json.decodeFromString(serializador, texto)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    private suspend fun marcandoSinConexion(vararg claves: String, bloque: suspend () -> Unit) = enUnaRegion {
        try {
            sinRedEsSinConexion { bloque() }
        } catch (e: SinConexion) {
            claves.forEach { dao.marcarSinConexion(deRegion(it)) }
            throw e
        }
    }

    private inline fun <T> sinRedEsSinConexion(bloque: () -> T): T =
        try {
            bloque()
        } catch (e: SinConexion) {
            throw e
        } catch (e: IOException) {
            throw SinConexion(e)
        }

    private fun minimo(pelicula: TraktMovieDto?, serie: TraktShowDto?): Titulo? = tituloMinimo(pelicula, serie)

    private fun TraktEpisodeDto.aEpisodio(): Episodio? = Episodio(season ?: return null, number ?: return null, title, runtime)

    private fun instante(texto: String?): Instant? =
        try {
            texto?.let(Instant::parse)
        } catch (_: DateTimeParseException) {
            null
        }

    /** Lo que se guarda de Inicio; la fecha y la marca de sin conexión van en sus columnas. */
    @Serializable
    private class CuerpoInicio(
        val enCurso: List<EnCurso>,
        val semana: List<EpisodioSemana>,
        val ultimos: List<Visto>,
        val vistoHasta: List<VistoHasta> = emptyList(),
    )

    private companion object {
        const val INICIO = "inicio"
        const val PENDIENTES = "pendientes"
        const val LISTAS_PROPIAS = "listas_propias"
        const val DIAS_SEMANA = 7L

        /** Series de las que se busca el siguiente, las más recientes (`CW_MAX_NEXT_UP_LOOKUPS` de la tele). */
        const val MAX_SIGUIENTES = 32

        val ZONA: ZoneId get() = RegionEnUso.actual.zona
        val json = Json { ignoreUnknownKeys = true }
    }
}

/** Lo que dice Trakt de un título (con su duración), a falta de la ficha de TMDB; null si no se puede ni nombrar. */
internal fun tituloMinimo(pelicula: TraktMovieDto?, serie: TraktShowDto?): Titulo? {
    val tipo = if (pelicula != null) Tipo.PELICULA else Tipo.SERIE
    val ids = (pelicula?.ids ?: serie?.ids)?.takeIf { it.tmdb != null || it.trakt != null } ?: return null
    val titulo = (pelicula?.title ?: serie?.title) ?: return null
    return Titulo.minimo(tipo, Ids(ids.tmdb, ids.imdb, ids.trakt), titulo, pelicula?.year ?: serie?.year)
        .copy(duracionMin = pelicula?.runtime ?: serie?.runtime)
}

/**
 * Cambia cada título mínimo por su ficha de TMDB: cada título una sola vez y como mucho [A_LA_VEZ] fichas en
 * paralelo. Sin `tmdb`, o si TMDB no da ficha, se queda el de Trakt.
 */
internal suspend fun RepositorioTitulos.resolver(minimos: List<Titulo>): Map<String, Titulo> = coroutineScope {
    val turnos = Semaphore(A_LA_VEZ)
    minimos.distinctBy { it.clave }.map { minimo ->
        async {
            val ficha = minimo.ids.tmdb?.let { tmdb -> turnos.withPermit { ficha(minimo.tipo, tmdb) } }
            minimo.clave to (ficha?.let { it.copy(duracionMin = it.duracionMin ?: minimo.duracionMin) } ?: minimo)
        }
    }.awaitAll().toMap()
}

private const val A_LA_VEZ = 6

/** El cuerpo de una respuesta buena. Trakt caído (5xx) es [SinConexion]; otro error, `HttpException`. */
internal fun <T> Response<T>.cuerpo(): T {
    if (code() >= 500) throw SinConexion(HttpException(this))
    if (!isSuccessful) throw HttpException(this)
    return body() ?: throw HttpException(this)
}
