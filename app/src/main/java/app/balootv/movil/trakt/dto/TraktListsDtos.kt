package app.balootv.movil.trakt.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

// Copiados de la tele (balootv/app/src/main/java/com/nuvio/tv/data/remote/dto/trakt/TraktListsDtos.kt) con los
// mismos nombres, solo lo que se lee. `TraktListItemDto` sirve también para la lista de seguimiento, como en la tele.
// Sin temporadas ni personas: la app solo apunta películas y series.

@JsonClass(generateAdapter = true)
data class TraktListItemDto(
    @Json(name = "rank") val rank: Int? = null,
    @Json(name = "id") val id: Long? = null,
    @Json(name = "listed_at") val listedAt: String? = null,
    @Json(name = "notes") val notes: String? = null,
    @Json(name = "type") val type: String? = null,
    @Json(name = "movie") val movie: TraktMovieDto? = null,
    @Json(name = "show") val show: TraktShowDto? = null,
    @Json(name = "episode") val episode: TraktEpisodeDto? = null,
)

/** Una lista propia del usuario (`users/me/lists`), solo lo que se lee: su nombre, su id y cuántos títulos tiene. */
@JsonClass(generateAdapter = true)
data class TraktUserListDto(
    @Json(name = "name") val name: String? = null,
    @Json(name = "item_count") val itemCount: Int? = null,
    @Json(name = "ids") val ids: TraktIdsDto? = null,
)
