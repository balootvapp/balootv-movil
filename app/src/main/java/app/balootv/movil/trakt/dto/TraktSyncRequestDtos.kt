package app.balootv.movil.trakt.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

// Lo que se escribe en Trakt (lista de seguimiento, ítems de una lista, historial, progreso oculto) y lo que responde. Propios, más
// cortos que los de la tele (`TraktListItemsMutationRequestDto`, `TraktHistoryAddRequestDto`): un solo tipo de ítem
// con los campos que usa la app. Moshi no escribe los null: `notes` y `watched_at` solo salen si los hay.

/** `{"movies": [...]}` o `{"shows": [...]}`, el cuerpo de todos los `POST` de añadir y quitar. */
@JsonClass(generateAdapter = true)
data class TraktSyncItemsDto(
    @Json(name = "movies") val movies: List<TraktSyncItemDto>? = null,
    @Json(name = "shows") val shows: List<TraktSyncItemDto>? = null,
)

@JsonClass(generateAdapter = true)
data class TraktSyncItemDto(
    @Json(name = "ids") val ids: TraktIdsDto,
    @Json(name = "notes") val notes: String? = null,
    @Json(name = "watched_at") val watchedAt: String? = null,
    @Json(name = "seasons") val seasons: List<TraktSyncSeasonDto>? = null,
)

/** Una temporada con los episodios vistos, para `sync/history` de un episodio suelto. */
@JsonClass(generateAdapter = true)
data class TraktSyncSeasonDto(
    @Json(name = "number") val number: Int,
    @Json(name = "episodes") val episodes: List<TraktSyncEpisodeDto>,
)

@JsonClass(generateAdapter = true)
data class TraktSyncEpisodeDto(
    @Json(name = "number") val number: Int,
    @Json(name = "watched_at") val watchedAt: String? = null,
)

/** Lo que responde Trakt al añadir (201) o quitar (200); la app solo mira el código. */
@JsonClass(generateAdapter = true)
data class TraktSyncResponseDto(
    @Json(name = "added") val added: TraktSyncCountDto? = null,
    @Json(name = "existing") val existing: TraktSyncCountDto? = null,
    @Json(name = "deleted") val deleted: TraktSyncCountDto? = null,
    @Json(name = "not_found") val notFound: TraktSyncNotFoundDto? = null,
)

@JsonClass(generateAdapter = true)
data class TraktSyncCountDto(
    @Json(name = "movies") val movies: Int? = null,
    @Json(name = "shows") val shows: Int? = null,
)

@JsonClass(generateAdapter = true)
data class TraktSyncNotFoundDto(
    @Json(name = "movies") val movies: List<TraktSyncItemDto>? = null,
    @Json(name = "shows") val shows: List<TraktSyncItemDto>? = null,
)


/** `sync/history/remove` por id de reproducción, para no tocar más que lo que se marcó (solo la debug lo usa). */
@JsonClass(generateAdapter = true)
data class TraktHistoryRemoveDto(
    @Json(name = "ids") val ids: List<Long>,
)

/**
 * `scrobble/{start|pause|stop}`: lo que se está viendo y por dónde va (`progress`, en %). Una película con `movie`; un
 * episodio con `show` y `episode` (numeración de Trakt). Como la tele: así sale en su Seguir viendo y al revés.
 */
@JsonClass(generateAdapter = true)
data class TraktScrobbleDto(
    @Json(name = "movie") val movie: TraktScrobbleItemDto? = null,
    @Json(name = "show") val show: TraktScrobbleItemDto? = null,
    @Json(name = "episode") val episode: TraktScrobbleEpisodeDto? = null,
    @Json(name = "progress") val progress: Double,
)

@JsonClass(generateAdapter = true)
data class TraktScrobbleItemDto(@Json(name = "ids") val ids: TraktIdsDto)

@JsonClass(generateAdapter = true)
data class TraktScrobbleEpisodeDto(@Json(name = "season") val season: Int, @Json(name = "number") val number: Int)
