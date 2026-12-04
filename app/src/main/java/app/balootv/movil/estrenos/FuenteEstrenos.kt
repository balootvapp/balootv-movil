package app.balootv.movil.estrenos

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
class FuenteEstrenosRed @Inject constructor(
    private val api: TraktApi,
    private val titulos: RepositorioTitulos,
) : FuenteEstrenos {

    override suspend fun recoger(): List<SerieEstrenos> = try {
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
                        Pedida(SerieEstrenos(titulo.copy(ids = titulo.ids.copy(trakt = trakt)), ultima, emision?.estrenos.orEmpty()), emision != null)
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

    private class Pedida(val serie: SerieEstrenos, val conTmdb: Boolean)

    private companion object {
        const val A_LA_VEZ = 6
        val TERMINADAS = setOf("ended", "canceled")
    }
}
