package app.balootv.movil.trakt.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/** `calendars/my/shows/{fecha}/{días}`: un episodio de una serie que se sigue. Propio; `first_aired` en UTC. */
@JsonClass(generateAdapter = true)
data class TraktCalendarShowDto(
    @Json(name = "first_aired") val firstAired: String? = null,
    @Json(name = "episode") val episode: TraktEpisodeDto? = null,
    @Json(name = "show") val show: TraktShowDto? = null,
)
