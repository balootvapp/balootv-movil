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

/**
 * `sync/watched/shows?extended=full,progress`: una serie vista con lo emitido (`show.aired_episodes`, sin
 * especiales) y lo visto por temporadas, de donde sale si está vista entera.
 */
@JsonClass(generateAdapter = true)
data class TraktWatchedShowProgresoDto(
    @Json(name = "show") val show: TraktShowConEmitidosDto? = null,
    @Json(name = "seasons") val seasons: List<TraktWatchedSeasonDto>? = null,
)

@JsonClass(generateAdapter = true)
data class TraktShowConEmitidosDto(
    @Json(name = "title") val title: String? = null,
    @Json(name = "year") val year: Int? = null,
    @Json(name = "ids") val ids: TraktIdsDto? = null,
    @Json(name = "aired_episodes") val airedEpisodes: Int? = null,
)

@JsonClass(generateAdapter = true)
data class TraktWatchedSeasonDto(
    @Json(name = "number") val number: Int? = null,
    @Json(name = "episodes") val episodes: List<TraktWatchedEpisodeDto>? = null,
)

@JsonClass(generateAdapter = true)
data class TraktWatchedEpisodeDto(
    @Json(name = "number") val number: Int? = null,
)

/** `sync/last_activities`: cuándo cambió por última vez lo visto de la cuenta. Solo lo que se lee. */
@JsonClass(generateAdapter = true)
data class TraktUltimasActividadesDto(
    @Json(name = "movies") val movies: TraktActividadDto? = null,
    @Json(name = "episodes") val episodes: TraktActividadDto? = null,
    @Json(name = "shows") val shows: TraktActividadDto? = null,
)

@JsonClass(generateAdapter = true)
data class TraktActividadDto(
    @Json(name = "watched_at") val watchedAt: String? = null,
    @Json(name = "hidden_at") val hiddenAt: String? = null,
)
