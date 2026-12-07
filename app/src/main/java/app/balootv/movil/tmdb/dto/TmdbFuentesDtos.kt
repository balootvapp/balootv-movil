package app.balootv.movil.tmdb.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

// Lo que el motor de fuentes pide a TMDB además de la ficha: el título en inglés, las fechas
// de estreno por país y las películas que se llaman igual.

/** `movie/{id}` o `tv/{id}` en inglés, con las traducciones y, en las películas, `release_dates`. */
@JsonClass(generateAdapter = true)
data class TmdbFuentesDto(
    @Json(name = "title") val title: String? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "release_date") val releaseDate: String? = null,
    @Json(name = "release_dates") val releaseDates: TmdbFechasEstrenoDto? = null,
    @Json(name = "translations") val traducciones: TmdbTraduccionesDto? = null,
) {
    /** El título de México (`es-MX`), o null si no hay o está vacío: el motor lo usa para delatar el latino. */
    val tituloMexico: String?
        get() = traducciones?.translations.orEmpty()
            .firstOrNull { it.idioma == "es" && it.pais == "MX" }
            ?.datos?.let { it.title ?: it.name }?.takeIf { it.isNotBlank() }
}

/** `append_to_response=translations`. */
@JsonClass(generateAdapter = true)
data class TmdbTraduccionesDto(@Json(name = "translations") val translations: List<TmdbTraduccionDto> = emptyList())

@JsonClass(generateAdapter = true)
data class TmdbTraduccionDto(
    @Json(name = "iso_639_1") val idioma: String? = null,
    @Json(name = "iso_3166_1") val pais: String? = null,
    @Json(name = "data") val datos: TmdbDatosTraduccionDto? = null,
)

@JsonClass(generateAdapter = true)
data class TmdbDatosTraduccionDto(
    @Json(name = "title") val title: String? = null,
    @Json(name = "name") val name: String? = null,
)

@JsonClass(generateAdapter = true)
data class TmdbFechasEstrenoDto(@Json(name = "results") val results: List<TmdbPaisFechasDto> = emptyList())

@JsonClass(generateAdapter = true)
data class TmdbPaisFechasDto(@Json(name = "release_dates") val releaseDates: List<TmdbFechaEstrenoDto> = emptyList())

/** `type`: 1-3 cines, 4 digital, 5 físico, 6 tele. */
@JsonClass(generateAdapter = true)
data class TmdbFechaEstrenoDto(
    @Json(name = "type") val type: Int? = null,
    @Json(name = "release_date") val releaseDate: String? = null,
)

/** `search/movie`. */
@JsonClass(generateAdapter = true)
data class TmdbBusquedaPeliculasDto(@Json(name = "results") val results: List<TmdbPeliculaBuscadaDto> = emptyList())

@JsonClass(generateAdapter = true)
data class TmdbPeliculaBuscadaDto(
    @Json(name = "id") val id: Int,
    @Json(name = "title") val title: String? = null,
    @Json(name = "original_title") val originalTitle: String? = null,
    @Json(name = "release_date") val releaseDate: String? = null,
    @Json(name = "vote_count") val voteCount: Int? = null,
)
