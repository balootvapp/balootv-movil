package app.balootv.movil.trakt.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

// Lo que lee Ideas. Propios; solo lo que se lee. Las recomendaciones y los relacionados llegan como
// listas de `TraktMovieDto` o `TraktShowDto` sueltos.

/** `sync/watched/movies`: una película vista y cuándo se vio por última vez. */
@JsonClass(generateAdapter = true)
data class TraktWatchedMovieDto(
    @Json(name = "plays") val plays: Int? = null,
    @Json(name = "last_watched_at") val lastWatchedAt: String? = null,
    @Json(name = "movie") val movie: TraktMovieDto? = null,
)

/** `movies|shows/watched/{weekly|monthly}`: lo más visto en Trakt; trae `movie` o `show`. */
@JsonClass(generateAdapter = true)
data class TraktMostWatchedDto(
    @Json(name = "watcher_count") val watcherCount: Int? = null,
    @Json(name = "play_count") val playCount: Int? = null,
    @Json(name = "movie") val movie: TraktMovieDto? = null,
    @Json(name = "show") val show: TraktShowDto? = null,
)
