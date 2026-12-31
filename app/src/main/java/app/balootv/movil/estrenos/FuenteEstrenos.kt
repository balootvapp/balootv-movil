package app.balootv.movil.estrenos

import app.balootv.cerebro.idioma.regionDeAhora
import app.balootv.cerebro.inicio.DiaDeEmision
import app.balootv.cerebro.inicio.ReglasSinSeguir
import app.balootv.cerebro.inicio.SerieSinContar
import app.balootv.cerebro.inicio.SeriesSinContar
import app.balootv.movil.dominio.MarcarEpisodioVisto
import app.balootv.movil.dominio.MarcarEpisodiosVistos
import app.balootv.movil.dominio.MarcarSerieVista
import app.balootv.movil.dominio.Operacion
import app.balootv.movil.trakt.ColaEscrituras
import kotlinx.coroutines.flow.first
import app.balootv.movil.trakt.EstadoCuenta
import app.balootv.movil.simkl.HistorialGuardado
import app.balootv.movil.dominio.Servicio
import app.balootv.movil.dominio.SerieEmision
import app.balootv.movil.dominio.HistorialCuenta
import app.balootv.cerebro.inicio.ProximoEpisodio
import app.balootv.movil.dominio.Episodio
import app.balootv.movil.dominio.EpisodioEmitido
import app.balootv.movil.dominio.Ids
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.episodios.RepositorioEpisodios
import app.balootv.movil.episodios.diasEnFicha
import app.balootv.movil.dominio.SerieEstrenos
import app.balootv.movil.dominio.SinConexion
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.tmdb.RepositorioTitulos
import app.balootv.movil.trakt.TraktApi
import app.balootv.movil.trakt.cuerpo
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import retrofit2.HttpException
import java.io.IOException
import java.time.Instant
import javax.inject.Inject

/** De dónde salen los estrenos (C3). Sin red, o con TMDB caído para todas, lanza [SinConexion]. */
interface FuenteEstrenos {
    suspend fun recoger(): List<SerieEstrenos>
}

/**
 * Las series vistas que pueden seguir (ni terminadas ni canceladas, con ids de Trakt y TMDB),
 * con la última temporada vista (`shows/{id}/progress/watched`) y el estreno de cada temporada (TMDB `tv/{id}`). Una
 * serie que Trakt o TMDB no saben dar se salta. Como mucho [A_LA_VEZ] series a la vez. Una que se ha abandonado en Trakt, o
 * que se ha puesto a cero, sin ver nada después (tampoco aquí, sin subir), va sin temporada vista: no se sigue.
 */
class FuenteEstrenosRed(
    private val api: TraktApi,
    private val titulos: RepositorioTitulos,
    private val noSeguidas: NoSeguidas = NoSeguidas { flowOf(emptySet()) },
    /** La lista de episodios de la ficha, de donde sale el día en que se emiten aquí. */
    private val episodios: RepositorioEpisodios? = null,
    private val ahora: () -> Instant = Instant::now,
    /** Las series vistas aquí que falta contarle a la cuenta: también se siguen. */
    private val sinContar: suspend () -> List<SerieSinContar> = { emptyList() },
    /** Sin Trakt (con SIMKL), lo visto en la cuenta; null con Trakt. */
    private val sinTrakt: suspend () -> HistorialCuenta? = { null },
) : FuenteEstrenos {

    @Inject constructor(
        api: TraktApi, titulos: RepositorioTitulos, cuenta: EstadoCuenta, historial: HistorialGuardado, noSeguidas: NoSeguidas,
        episodios: RepositorioEpisodios, reloj: Reloj, cola: ColaEscrituras,
    ) : this(
        api, titulos, noSeguidas, episodios, reloj::ahora, { seriesPorSubir(cola.operacionesPorSubir().first()) },
        { if (cuenta.servicio.first() == Servicio.SIMKL) historial.leer() ?: HistorialCuenta(emptyList()) else null },
    )

    override suspend fun recoger(): List<SerieEstrenos> = try {
        sinTrakt()?.let { return deLoVisto(it) }
        coroutineScope {
            val turnos = Semaphore(A_LA_VEZ)
            // Si no se sabe cuáles se han abandonado, salen todas.
            val abandonadas = async { api.seriesOcultas("dropped").orEmpty().mapNotNull { o -> o.show?.ids?.trakt?.let { it to instante(o.hiddenAt) } }.toMap() }
            val vistas = api.getWatchedShows().cuerpo()
            val porContar = SeriesSinContar.juntar(sinContar())
            val conocidas = vistas.mapNotNullTo(HashSet()) { it.show?.ids?.tmdb }
            val nuevas = porContar.filter { it.tmdb !in conocidas }.sortedByDescending { it.en }.take(ReglasSinSeguir.A_MIRAR)
                .map { s -> async { turnos.withPermit { deLoSinContar(s) } } }
            val pedidas = vistas.mapNotNull { vista ->
                val serie = vista.show ?: return@mapNotNull null
                val trakt = serie.ids?.trakt ?: return@mapNotNull null
                val tmdb = serie.ids.tmdb ?: return@mapNotNull null
                if (serie.status?.lowercase() in TERMINADAS) return@mapNotNull null
                val cero = instante(vista.resetAt)
                val minimo = Titulo.minimo(Tipo.SERIE, Ids(tmdb, serie.ids.imdb, trakt), serie.title.orEmpty(), serie.year)
                val sinLlegar = porContar.firstOrNull { it.tmdb == tmdb }
                async {
                    val fuera = abandonadas.await()
                    // Lo visto aquí después de abandonarla o de ponerla a cero, y que Trakt aún no sabe, la trae de vuelta.
                    val dejada = trakt in fuera && !((fuera[trakt] ?: instante(vista.lastWatchedAt))?.let { sinLlegar?.en?.isAfter(it) } ?: false)
                    val aCero = cero != null && !desde(vista.lastWatchedAt, cero) && sinLlegar?.en?.isBefore(cero) != false
                    if (dejada || aCero) {
                        return@async Pedida(SerieEstrenos(minimo, 0, emptyMap()), conTmdb = null)
                    }
                    turnos.withPermit {
                        val progreso = try {
                            api.getShowProgress(trakt).cuerpo()
                        } catch (_: HttpException) {
                            return@withPermit null
                        }
                        // Puesta a cero, solo cuentan los episodios vistos desde entonces.
                        val deCero = instante(progreso.resetAt) ?: cero
                        val ultima = progreso.seasons.orEmpty()
                            .filter { t ->
                                (t.number ?: 0) > 0 &&
                                    if (deCero == null) (t.completed ?: 0) > 0 else t.episodes.orEmpty().any { it.visto(deCero) }
                            }
                            .maxOfOrNull { it.number!! } ?: 0
                        val emision = titulos.emisionSerie(tmdb)
                        val aqui = sinLlegar?.takeIf { deCero?.let(it.en::isBefore) != true }?.let { it.temporada ?: ultimaEstrenada(emision) } ?: 0
                        val titulo = emision?.titulo ?: minimo
                        Pedida(conDiaDeAqui(titulo.copy(ids = titulo.ids.copy(trakt = trakt)), minimo.ids.imdb, maxOf(ultima, aqui), emision), emision != null)
                    }
                }
            }.awaitAll().filterNotNull() + nuevas.awaitAll()
            // TMDB no dio ninguna: es que no hay red para TMDB, no que no haya estrenos.
            if (pedidas.any { it.conTmdb != null } && pedidas.none { it.conTmdb == true }) throw SinConexion()
            pedidas.filter { it.conTmdb != false }.map { it.serie }
        }
    } catch (e: IOException) {
        throw SinConexion(e)
    }

    /**
     * Con SIMKL: las series vistas más recientes de la cuenta ([ReglasSinSeguir.aMirar]), sin las abandonadas, con la última temporada vista que dice
     * SIMKL y la ficha de TMDB. No se sabe cuáles han terminado, así que se miran todas las recientes. También las que falta contarle.
     */
    private suspend fun deLoVisto(historial: HistorialCuenta): List<SerieEstrenos> = coroutineScope {
        val turnos = Semaphore(A_LA_VEZ)
        val faltan = SeriesSinContar.faltan(sinContar(), historial.vistos).associateBy { it.tmdb }
        val vistas = historial.vistos.filter { it.serie && it.ultimaTemporada > 0 && it.tmdb != null && it.estado != SeriesSinContar.ABANDONADA && it.tmdb !in faltan }
            .map { it.tmdb to it.vistoEn }
        val porTmdb = historial.vistos.filter { it.serie && it.tmdb != null }.associateBy { it.tmdb }
        val candidatas = (vistas + faltan.values.map { it.tmdb to it.en }).sortedByDescending { it.second }.map { it.first }
        val pedidas = ReglasSinSeguir.aMirar(candidatas, noSeguidas.numeros().first()) { it }
            .map { tmdb ->
                async {
                    turnos.withPermit {
                        faltan[tmdb]?.let { return@withPermit deLoSinContar(it) }
                        val v = porTmdb.getValue(tmdb)
                        val emision = titulos.emisionSerie(v.tmdb!!)
                        val titulo = emision?.titulo?.let { t -> t.copy(ids = t.ids.copy(imdb = t.ids.imdb ?: v.imdb)) } ?: v.titulo()
                        Pedida(conDiaDeAqui(titulo, v.imdb, v.ultimaTemporada, emision), emision != null)
                    }
                }
            }.awaitAll()
        if (pedidas.isNotEmpty() && pedidas.none { it.conTmdb == true }) throw SinConexion()
        pedidas.filter { it.conTmdb == true }.map { it.serie }
    }

    /** Una serie que la cuenta no tiene. Marcada entera, va por la última temporada estrenada. */
    private suspend fun deLoSinContar(s: SerieSinContar): Pedida {
        val emision = titulos.emisionSerie(s.tmdb)
        val ultima = s.temporada ?: ultimaEstrenada(emision) ?: 1
        val titulo = emision?.titulo ?: Titulo.minimo(Tipo.SERIE, Ids(s.tmdb, s.imdb), s.nombre, null)
        return Pedida(conDiaDeAqui(titulo, s.imdb, ultima, emision), emision != null)
    }

    private suspend fun ultimaEstrenada(emision: SerieEmision?): Int? {
        val hoy = ahora().atZone(regionDeAhora().zona).toLocalDate()
        return emision?.estrenos.orEmpty().filterValues { !it.isAfter(hoy) }.keys.maxOrNull()
    }

    private fun instante(texto: String?): Instant? = texto?.let { runCatching { Instant.parse(it) }.getOrNull() }

    private fun desde(visto: String?, cero: Instant): Boolean = instante(visto)?.isBefore(cero) == false

    /** La serie con sus estrenos, y el próximo episodio en el día que dice su ficha ([DiaDeEmision]). */
    private suspend fun conDiaDeAqui(titulo: Titulo, imdb: String?, ultima: Int, emision: SerieEmision?): SerieEstrenos {
        val zona = regionDeAhora().zona
        val deTmdb = emision?.proximoEpisodio.conFecha()
        val serie = titulo.copy(ids = titulo.ids.copy(imdb = titulo.ids.imdb ?: imdb))
        val proximo = if (ultima <= 0 || episodios == null) deTmdb else
            DiaDeEmision.proximo(deTmdb, emision?.ultimoEpisodio.conFecha(), ahora().atZone(zona).toLocalDate()) { t, e ->
                episodios.diasEnFicha(serie, Episodio(t, e, null, null), zona)
            }
        return SerieEstrenos(titulo, ultima, DiaDeEmision.estrenos(emision?.estrenos.orEmpty(), proximo), proximo)
    }

    private fun EpisodioEmitido?.conFecha(): ProximoEpisodio? = this?.fecha?.let { ProximoEpisodio(temporada, numero, it) }

    /** [conTmdb] null: no hizo falta preguntarle. */
    private class Pedida(val serie: SerieEstrenos, val conTmdb: Boolean?)

    private companion object {
        const val A_LA_VEZ = 6
        val TERMINADAS = setOf("ended", "canceled")
    }
}

/** Las series con algo marcado visto que sigue en la cola ([operaciones]): a la cuenta le falta saberlo, o no las conoce. */
internal fun seriesPorSubir(operaciones: List<Operacion>): List<SerieSinContar> = operaciones.mapNotNull { o ->
    when (o) {
        is MarcarEpisodioVisto -> SerieSinContar(o.tmdbId, null, "", o.temporada, o.vistoEn)
        is MarcarEpisodiosVistos -> o.episodios.maxOfOrNull { it.temporada }?.let { SerieSinContar(o.tmdbId, null, "", it, o.vistoEn) }
        is MarcarSerieVista -> SerieSinContar(o.tmdbId, null, "", null, o.vistoEn)
        else -> null
    }
}
