package app.balootv.movil.episodios

import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonEncodingException
import app.balootv.movil.dominio.Episodio
import app.balootv.movil.dominio.EpisodioTele
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.tmdb.TmdbApi
import app.balootv.movil.tmdb.dto.TmdbEpisodioDto
import app.balootv.movil.trakt.TraktApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Los episodios de una serie como los numera la tele. Nunca lanza: si algo falla, null (o lo que ya había). */
interface RepositorioEpisodios {
    /** Los de Cinemeta por IMDb, sin especiales; null sin IMDb o si Cinemeta falla. */
    suspend fun episodios(serie: Titulo): List<EpisodioTele>?

    /** [episodios] de [temporada] con el nombre y la duración de TMDB en castellano, donde TMDB los tenga. */
    suspend fun enCastellano(serie: Titulo, temporada: Int, episodios: List<EpisodioTele>): List<EpisodioTele>

    /** [episodio] (numeración de Trakt) como lo numera la tele; null si no se sabe. */
    suspend fun enLaTele(serie: Titulo, episodio: Episodio): Episodio?

    /** Los episodios vistos en la cuenta (Trakt o SIMKL), como (temporada, número) de la tele y sin especiales; null si no se sabe. */
    suspend fun vistos(serie: Titulo): Set<Pair<Int, Int>>? = null

    /** Al revés que [enLaTele]: el episodio de la tele (y de los addons) como lo numera Trakt; null si no se sabe. */
    suspend fun enTrakt(serie: Titulo, episodio: Episodio): Episodio? = null

    /**
     * Lo que dura el episodio [temporada]x[numero] (numeración de la tele) según TMDB: lo mismo que enseña la lista de
     * episodios de la ficha, para que «Quedan…» diga lo mismo en la ficha y en «Seguir viendo». Null si no se sabe.
     */
    suspend fun duracion(serie: Titulo, temporada: Int, numero: Int): Int? = null
}

/**
 * [episodio] (de Trakt) como lo numera la tele, para enseñarlo; si no se sabe, falla o tarda más de [esperaMs], el de
 * Trakt. Las escrituras siguen con el de Trakt: esto es solo lo que se lee en pantalla.
 */
suspend fun RepositorioEpisodios.paraEnsenar(serie: Titulo, episodio: Episodio, esperaMs: Long = ESPERA_NUMERACION_MS): Episodio =
    try {
        withTimeoutOrNull(esperaMs) { enLaTele(serie, episodio) } ?: episodio
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        episodio
    }

const val ESPERA_NUMERACION_MS = 5_000L

/**
 * Los episodios vistos de una serie según SIMKL, de lo que ya está guardado en el aparato y en la numeración de SIMKL
 * (la de TMDB, la misma de Trakt); vacío si SIMKL no tiene nada visto de ella. Null si la cuenta vinculada no es SIMKL
 * o aún no se ha guardado nada: entonces se pregunta a Trakt.
 */
fun interface VistosDeSimkl {
    suspend fun de(serie: Titulo): Set<Pair<Int, Int>>?
}

/** Lo pedido se guarda en memoria mientras vive la app; las series a medias son pocas y cambian poco. */
@Singleton
class RepositorioEpisodiosRed @Inject constructor(
    private val cinemeta: CinemetaApi,
    private val trakt: TraktApi,
    private val tmdb: TmdbApi,
    private val simkl: VistosDeSimkl,
) : RepositorioEpisodios {

    private val cerrojo = Mutex()
    private val deCinemeta = mutableMapOf<String, List<EpisodioTele>>()
    private val deTrakt = mutableMapOf<String, List<EntradaEpisodio>>()
    private val deTmdb = mutableMapOf<Pair<Int, Int>, Map<Int?, TmdbEpisodioDto>>()
    private val deEstructura = mutableMapOf<Int, Map<Int, Int>>()

    override suspend fun episodios(serie: Titulo): List<EpisodioTele>? {
        val imdb = serie.ids.imdb ?: return null
        cerrojo.withLock { deCinemeta[imdb] }?.let { return it }
        val episodios = pedir { Cinemeta.episodios(cinemeta.serie(imdb)) }?.takeIf { it.isNotEmpty() } ?: return null
        cerrojo.withLock { deCinemeta[imdb] = episodios }
        return episodios
    }

    /**
     * Si TMDB reparte los episodios en otras temporadas que la tele (DAN DA DAN), se casan por posición
     * ([NumeracionTele.aOtra]); sin la ficha de TMDB, por número, como la tele.
     */
    override suspend fun enCastellano(serie: Titulo, temporada: Int, episodios: List<EpisodioTele>): List<EpisodioTele> {
        val tmdbId = serie.ids.tmdb ?: return episodios
        val tele = episodios(serie).orEmpty().map { EntradaEpisodio(it.temporada, it.numero, it.nombre) }
        val estructura = estructuraTmdb(tmdbId)
        val enTmdb = episodios.associateWith { episodio ->
            if (estructura.isEmpty() || tele.isEmpty()) episodio.temporada to episodio.numero
            else NumeracionTele.aOtra(episodio.temporada, episodio.numero, tele, estructura)
        }
        val temporadas = enTmdb.values.filterNotNull().map { it.first }.distinct()
            .associateWith { t -> temporadaTmdb(tmdbId, t) }
        return episodios.map { episodio ->
            val (t, n) = enTmdb[episodio] ?: return@map episodio
            val deTmdb = temporadas[t]?.get(n) ?: return@map episodio
            episodio.copy(
                nombre = deTmdb.name?.takeIf { it.isNotBlank() } ?: episodio.nombre,
                duracionMin = deTmdb.runtime ?: episodio.duracionMin,
            )
        }
    }

    /** Cuántos episodios tiene cada temporada en TMDB; vacío si falla, y un fallo no se guarda. */
    private suspend fun estructuraTmdb(tmdbId: Int): Map<Int, Int> {
        cerrojo.withLock { deEstructura[tmdbId] }?.let { return it }
        val ficha = pedir { tmdb.ficha("tv", tmdbId) } ?: return emptyMap()
        val estructura = ficha.seasons.orEmpty()
            .mapNotNull { t -> (t.seasonNumber ?: return@mapNotNull null) to (t.episodeCount ?: return@mapNotNull null) }.toMap()
        cerrojo.withLock { deEstructura[tmdbId] = estructura }
        return estructura
    }

    /** Una temporada de TMDB por número de episodio; un fallo no se guarda. */
    private suspend fun temporadaTmdb(tmdbId: Int, temporada: Int): Map<Int?, TmdbEpisodioDto>? {
        val clave = tmdbId to temporada
        cerrojo.withLock { deTmdb[clave] }?.let { return it }
        val episodios = pedir { tmdb.temporada(tmdbId, temporada) }?.episodes?.associateBy { it.episodeNumber } ?: return null
        cerrojo.withLock { deTmdb[clave] = episodios }
        return episodios
    }

    override suspend fun duracion(serie: Titulo, temporada: Int, numero: Int): Int? =
        enCastellano(serie, temporada, listOf(EpisodioTele(temporada, numero, null))).firstOrNull()?.duracionMin?.takeIf { it > 0 }

    override suspend fun enLaTele(serie: Titulo, episodio: Episodio): Episodio? {
        val tele = episodios(serie)?.map { EntradaEpisodio(it.temporada, it.numero, it.nombre) } ?: return null
        val enTele = NumeracionTele.deTrakt(episodio.temporada, episodio.numero, episodio.nombre, temporadasTrakt(serie), tele)
            ?: return null
        return episodio.copy(temporada = enTele.temporada, numero = enTele.numero)
    }

    override suspend fun enTrakt(serie: Titulo, episodio: Episodio): Episodio? {
        val tele = episodios(serie)?.map { EntradaEpisodio(it.temporada, it.numero, it.nombre) } ?: return null
        val trakt = temporadasTrakt(serie).takeIf { it.isNotEmpty() } ?: return null
        // La misma regla que [enLaTele], con las numeraciones cambiadas de lado.
        val enTrakt = NumeracionTele.deTrakt(episodio.temporada, episodio.numero, episodio.nombre, tele, trakt) ?: return null
        return episodio.copy(temporada = enTrakt.temporada, numero = enTrakt.numero)
    }

    /**
     * Sin guardar: cambia cada vez que se ve algo. Lo que no se sabe pasar a la tele (sin Cinemeta) no cuenta; si no
     * se sabe pasar ninguno, null. Con SIMKL sale de lo visto guardado de la cuenta, sin pedir nada a SIMKL: el
     * progreso de Trakt pide sesión de Trakt y sin ella no hay marca de visto.
     */
    override suspend fun vistos(serie: Titulo): Set<Pair<Int, Int>>? {
        val enCuenta = simkl.de(serie)?.map { (temporada, numero) -> Episodio(temporada, numero, null, null) } ?: run {
            val imdb = serie.ids.imdb ?: return null
            val progreso = pedir { trakt.getShowProgressImdb(imdb) }?.takeIf { it.isSuccessful }?.body() ?: return null
            progreso.seasons.orEmpty().filter { (it.number ?: 0) > 0 }.flatMap { temporada ->
                temporada.episodes.orEmpty().filter { it.completed == true }
                    .mapNotNull { e -> e.number?.let { Episodio(temporada.number!!, it, null, null) } }
            }
        }
        if (enCuenta.isEmpty()) return emptySet()
        return enCuenta.mapNotNull { enLaTele(serie, it)?.let { e -> e.temporada to e.numero } }.toSet().ifEmpty { null }
    }

    /** Sin ellas solo se puede emparejar por título; un fallo no se guarda, para volver a intentarlo. */
    private suspend fun temporadasTrakt(serie: Titulo): List<EntradaEpisodio> {
        val imdb = serie.ids.imdb ?: return emptyList()
        cerrojo.withLock { deTrakt[imdb] }?.let { return it }
        val respuesta = pedir { trakt.getShowSeasons(imdb) }?.takeIf { it.isSuccessful } ?: return emptyList()
        val entradas = respuesta.body().orEmpty().aEntradas()
        cerrojo.withLock { deTrakt[imdb] = entradas }
        return entradas
    }
}

/** Sin red, una respuesta de error o un JSON que no se entiende: null. La cancelación sí se propaga. */
internal suspend fun <T> pedir(bloque: suspend () -> T): T? =
    try {
        bloque()
    } catch (_: IOException) {
        null
    } catch (_: HttpException) {
        null
    } catch (_: JsonDataException) {
        null
    } catch (_: JsonEncodingException) {
        null
    }
