package app.balootv.movil.trakt.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import java.time.Instant

/**
 * `sync/playback`. Copiado de la tele (balootv/app/src/main/java/com/nuvio/tv/data/remote/dto/trakt/TraktSyncDtos.kt)
 * con el mismo nombre; `progress` va en tanto por ciento.
 */
@JsonClass(generateAdapter = true)
data class TraktPlaybackItemDto(
    @Json(name = "id") val id: Long? = null,
    @Json(name = "type") val type: String? = null,
    @Json(name = "progress") val progress: Float? = null,
    @Json(name = "paused_at") val pausedAt: String? = null,
    @Json(name = "movie") val movie: TraktMovieDto? = null,
    @Json(name = "show") val show: TraktShowDto? = null,
    @Json(name = "episode") val episode: TraktEpisodeDto? = null,
)

/** `users/hidden/{sección}`: lo oculto y cuándo. Se piden solo series. */
@JsonClass(generateAdapter = true)
data class TraktHiddenItemDto(
    @Json(name = "hidden_at") val hiddenAt: String? = null,
    @Json(name = "type") val type: String? = null,
    @Json(name = "show") val show: TraktShowDto? = null,
)

/** `sync/history`: películas y episodios. Propio (la tele solo tiene el de episodios). */
@JsonClass(generateAdapter = true)
data class TraktHistoryItemDto(
    @Json(name = "id") val id: Long? = null,
    @Json(name = "watched_at") val watchedAt: String? = null,
    @Json(name = "action") val action: String? = null,
    @Json(name = "type") val type: String? = null,
    @Json(name = "movie") val movie: TraktMovieDto? = null,
    @Json(name = "show") val show: TraktShowDto? = null,
    @Json(name = "episode") val episode: TraktEpisodeDto? = null,
)

/**
 * `sync/watched/shows?extended=full`: una serie vista y cuándo se vio por última vez. Propio. Trakt ya no manda las
 * temporadas aquí (ni sin `extended`, ni con `noseasons` quitado); salen de [TraktShowProgressDto].
 */
@JsonClass(generateAdapter = true)
data class TraktWatchedShowDto(
    @Json(name = "plays") val plays: Int? = null,
    @Json(name = "last_watched_at") val lastWatchedAt: String? = null,
    @Json(name = "show") val show: TraktShowDto? = null,
    /** Cuándo se puso a cero la serie: lo visto antes ya no cuenta. */
    @Json(name = "reset_at") val resetAt: String? = null,
)

/** Lo que contesta `users/hidden/calendar` al quitar o devolver series: las que Trakt no conoce. */
@JsonClass(generateAdapter = true)
data class TraktOcultarDto(@Json(name = "not_found") val noEstan: TraktNoEstanDto? = null)

@JsonClass(generateAdapter = true)
data class TraktNoEstanDto(@Json(name = "shows") val shows: List<TraktHiddenItemDto>? = null)

/** `shows/{id}/progress/watched`: lo emitido y lo visto de cada temporada. Propio; solo lo que se lee. */
@JsonClass(generateAdapter = true)
data class TraktShowProgressDto(
    @Json(name = "aired") val aired: Int? = null,
    @Json(name = "completed") val completed: Int? = null,
    @Json(name = "last_watched_at") val lastWatchedAt: String? = null,
    @Json(name = "seasons") val seasons: List<TraktProgressSeasonDto>? = null,
    @Json(name = "reset_at") val resetAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class TraktProgressSeasonDto(
    @Json(name = "number") val number: Int? = null,
    @Json(name = "aired") val aired: Int? = null,
    @Json(name = "completed") val completed: Int? = null,
    @Json(name = "episodes") val episodes: List<TraktProgressEpisodeDto>? = null,
)

@JsonClass(generateAdapter = true)
data class TraktProgressEpisodeDto(
    @Json(name = "number") val number: Int? = null,
    @Json(name = "completed") val completed: Boolean? = null,
    @Json(name = "last_watched_at") val lastWatchedAt: String? = null,
) {
    /** Si está visto. En una serie puesta a cero ([cero]), solo si se ha visto desde entonces. */
    fun visto(cero: Instant?): Boolean =
        completed == true && (cero == null || lastWatchedAt?.let { runCatching { Instant.parse(it) }.getOrNull() }?.isBefore(cero) == false)
}
