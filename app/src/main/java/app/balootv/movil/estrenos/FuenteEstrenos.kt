package app.balootv.movil.estrenos

import kotlinx.coroutines.flow.first
import app.balootv.movil.trakt.EstadoCuenta
import app.balootv.movil.simkl.HistorialGuardado
import app.balootv.movil.dominio.Servicio
import app.balootv.movil.dominio.SerieEmision
import app.balootv.movil.dominio.HistorialCuenta
import app.balootv.cerebro.inicio.ProximoEpisodio
import app.balootv.movil.dominio.Ids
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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

/** De dónde salen los estrenos (C3). Sin red, o con TMDB caído para todas, lanza [SinConexion]. */
interface FuenteEstrenos {
    suspend fun recoger(): List<SerieEstrenos>
}

/**
 * Las series vistas que pueden seguir (ni terminadas ni canceladas, con ids de Trakt y TMDB),
 * con la última temporada vista (`shows/{id}/progress/watched`) y el estreno de cada temporada (TMDB `tv/{id}`). Una
 * serie que Trakt o TMDB no saben dar se salta. Como mucho [A_LA_VEZ] series a la vez.
 */
class FuenteEstrenosRed(
    private val api: TraktApi,
    private val titulos: RepositorioTitulos,
    /** Sin Trakt (con SIMKL), lo visto en la cuenta; null con Trakt. */
    private val sinTrakt: suspend () -> HistorialCuenta? = { null },
) : FuenteEstrenos {

    @Inject constructor(api: TraktApi, titulos: RepositorioTitulos, cuenta: EstadoCuenta, historial: HistorialGuardado) :
        this(api, titulos, { if (cuenta.servicio.first() == Servicio.SIMKL) historial.leer() ?: HistorialCuenta(emptyList()) else null })

    override suspend fun recoger(): List<SerieEstrenos> = try {
        sinTrakt()?.let { return deLoVisto(it) }
        coroutineScope {
            val turnos = Semaphore(A_LA_VEZ)
            val pedidas = api.getWatchedShows().cuerpo().mapNotNull { vista ->
                val serie = vista.show ?: return@mapNotNull null
                val trakt = serie.ids?.trakt ?: return@mapNotNull null
                val tmdb = serie.ids.tmdb ?: return@mapNotNull null
                if (serie.status?.lowercase() in TERMINADAS) return@mapNotNull null
                async {
                    turnos.withPermit {
                        val progreso = try {
                            api.getShowProgress(trakt).cuerpo()
                        } catch (_: HttpException) {
                            return@withPermit null
                        }
                        val ultima = progreso.seasons.orEmpty()
                            .filter { (it.number ?: 0) > 0 && (it.completed ?: 0) > 0 }
                            .maxOfOrNull { it.number!! } ?: 0
                        val emision = titulos.emisionSerie(tmdb)
                        val titulo = emision?.titulo
                            ?: Titulo.minimo(Tipo.SERIE, Ids(tmdb, serie.ids.imdb, trakt), serie.title.orEmpty(), serie.year)
                        Pedida(SerieEstrenos(titulo.copy(ids = titulo.ids.copy(trakt = trakt)), ultima, emision?.estrenos.orEmpty(), emision?.proximo()), emision != null)
                    }
                }
            }.awaitAll().filterNotNull()
            // TMDB no dio ninguna: es que no hay red para TMDB, no que no haya estrenos.
            if (pedidas.isNotEmpty() && pedidas.none { it.conTmdb }) throw SinConexion()
            pedidas.filter { it.conTmdb }.map { it.serie }
        }
    } catch (e: IOException) {
        throw SinConexion(e)
    }

    /**
     * Con SIMKL: las [SERIES_A_MIRAR] series vistas más recientes de la cuenta, con la última temporada vista que dice
     * SIMKL y la ficha de TMDB. No se sabe cuáles han terminado, así que se miran todas las recientes.
     */
    private suspend fun deLoVisto(historial: HistorialCuenta): List<SerieEstrenos> = coroutineScope {
        val turnos = Semaphore(A_LA_VEZ)
        val pedidas = historial.vistos.filter { it.serie && it.ultimaTemporada > 0 && it.tmdb != null }
            .sortedByDescending { it.vistoEn }.take(SERIES_A_MIRAR)
            .map { v ->
                async {
                    turnos.withPermit {
                        val emision = titulos.emisionSerie(v.tmdb!!)
                        val titulo = emision?.titulo?.let { t -> t.copy(ids = t.ids.copy(imdb = t.ids.imdb ?: v.imdb)) } ?: v.titulo()
                        Pedida(SerieEstrenos(titulo, v.ultimaTemporada, emision?.estrenos.orEmpty(), emision?.proximo()), emision != null)
                    }
                }
            }.awaitAll()
        if (pedidas.isNotEmpty() && pedidas.none { it.conTmdb }) throw SinConexion()
        pedidas.filter { it.conTmdb }.map { it.serie }
    }

    private fun SerieEmision.proximo(): ProximoEpisodio? =
        proximoEpisodio?.let { p -> p.fecha?.let { ProximoEpisodio(p.temporada, p.numero, it) } }

    private class Pedida(val serie: SerieEstrenos, val conTmdb: Boolean)

    private companion object {
        const val A_LA_VEZ = 6
        const val SERIES_A_MIRAR = 15
        val TERMINADAS = setOf("ended", "canceled")
    }
}
