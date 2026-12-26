package app.balootv.movil.trakt.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import app.balootv.movil.dominio.Limites

// `users/settings`. El de la tele (TraktAuthDtos.kt) solo lee `user`; este lee también `limits`.

@JsonClass(generateAdapter = true)
data class TraktUserSettingsResponseDto(
    @Json(name = "user") val user: TraktUserDto? = null,
    @Json(name = "limits") val limits: TraktLimitsDto? = null,
)

@JsonClass(generateAdapter = true)
data class TraktUserDto(
    @Json(name = "username") val username: String? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "ids") val ids: TraktUserIdsDto? = null,
)

@JsonClass(generateAdapter = true)
data class TraktUserIdsDto(
    @Json(name = "slug") val slug: String? = null,
)

@JsonClass(generateAdapter = true)
data class TraktLimitsDto(
    @Json(name = "list") val list: TraktLimiteListasDto? = null,
    @Json(name = "watchlist") val watchlist: TraktLimiteItemsDto? = null,
    @Json(name = "notes") val notes: TraktLimiteItemsDto? = null,
)

@JsonClass(generateAdapter = true)
data class TraktLimiteListasDto(
    @Json(name = "count") val count: Int? = null,
    @Json(name = "item_count") val itemCount: Int? = null,
)

@JsonClass(generateAdapter = true)
data class TraktLimiteItemsDto(
    @Json(name = "item_count") val itemCount: Int? = null,
)

/** Los límites, o `null` si falta alguno de los tres que siempre trae Trakt. */
fun TraktLimitsDto.aLimites(): Limites? {
    val listas = list?.count ?: return null
    val itemsPorLista = list.itemCount ?: return null
    val enWatchlist = watchlist?.itemCount ?: return null
    return Limites(listas, itemsPorLista, enWatchlist, notes?.itemCount)
}
