package app.balootv.movil.episodios

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import app.balootv.movil.dominio.EpisodioTele
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.concurrent.TimeUnit

/**
 * Cinemeta, el catálogo público de Stremio que usa la tele para la lista de episodios de una serie (por IMDb). Su
 * numeración es la de la tele, que no siempre es la de Trakt ni la de TMDB. Sin clave.
 */
interface CinemetaApi {
    @GET("meta/series/{imdb}.json")
    suspend fun serie(@Path("imdb") imdb: String): CinemetaRespuestaDto

    /** La ficha de una película (`movie`) o una serie (`series`), para la nota de IMDb. */
    @GET("meta/{tipo}/{imdb}.json")
    suspend fun meta(@Path("tipo") tipo: String, @Path("imdb") imdb: String): CinemetaRespuestaDto
}

@JsonClass(generateAdapter = true)
data class CinemetaRespuestaDto(@Json(name = "meta") val meta: CinemetaMetaDto? = null)

/** `imdbRating` llega como texto («8.3»), o vacío si IMDb aún no tiene nota. */
@JsonClass(generateAdapter = true)
data class CinemetaMetaDto(
    @Json(name = "videos") val videos: List<CinemetaVideoDto>? = null,
    @Json(name = "imdbRating") val imdbRating: String? = null,
)

/**
 * Cinemeta trae el número en `episode` y, repetido, en `number`; el título, en `name` o, en otras series (La casa de
 * papel), en `title`. La tele lee `name ?: title` (`MetaMapper.kt`).
 */
@JsonClass(generateAdapter = true)
data class CinemetaVideoDto(
    @Json(name = "season") val season: Int? = null,
    @Json(name = "episode") val episode: Int? = null,
    @Json(name = "number") val number: Int? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "title") val title: String? = null,
    @Json(name = "released") val released: String? = null,
    @Json(name = "thumbnail") val thumbnail: String? = null,
)

object Cinemeta {
    const val BASE = "https://v3-cinemeta.strem.io/"

    val moshi: Moshi = Moshi.Builder().build()

    fun cliente(): OkHttpClient = OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build()

    fun retrofit(base: HttpUrl, cliente: OkHttpClient): Retrofit =
        Retrofit.Builder()
            .baseUrl(base)
            .client(cliente)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()

    /** Los episodios en orden, sin los especiales (temporada 0), como los cuenta la tele al emparejar con Trakt. */
    fun episodios(respuesta: CinemetaRespuestaDto): List<EpisodioTele> =
        respuesta.meta?.videos.orEmpty()
            .mapNotNull { video ->
                val temporada = video.season?.takeIf { it > 0 } ?: return@mapNotNull null
                val numero = video.episode ?: video.number ?: return@mapNotNull null
                val nombre = (video.name ?: video.title)?.takeIf { it.isNotBlank() }
                EpisodioTele(temporada, numero, nombre, emision = instante(video.released), imagen = video.thumbnail?.takeIf { it.startsWith("https://") })
            }
            .distinctBy { it.temporada to it.numero }
            .sortedWith(compareBy(EpisodioTele::temporada, EpisodioTele::numero))

    /** La nota de IMDb, como la lee la tele (`NotaImdb.kt`): con punto o coma; vacía o 0, sin nota. */
    fun nota(respuesta: CinemetaRespuestaDto): Float? =
        respuesta.meta?.imdbRating?.replace(',', '.')?.toFloatOrNull()?.takeIf { it > 0f }

    private fun instante(texto: String?): Instant? =
        try {
            texto?.let(Instant::parse)
        } catch (_: DateTimeParseException) {
            null
        }
}
