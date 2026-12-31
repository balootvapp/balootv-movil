package app.balootv.movil.tmdb.dto

import app.balootv.cerebro.catalogo.CreditoTmdb
import app.balootv.cerebro.catalogo.PapelDeSerie
import app.balootv.cerebro.catalogo.Reparto
import app.balootv.cerebro.catalogo.TipoFila
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import app.balootv.movil.dominio.EpisodioEmitido
import app.balootv.movil.dominio.SerieEmision
import app.balootv.movil.dominio.IMAGENES
import app.balootv.movil.dominio.Ids
import app.balootv.movil.dominio.PapelFicha
import app.balootv.movil.dominio.ParteSaga
import app.balootv.movil.dominio.PersonaFicha
import app.balootv.movil.dominio.Plataforma
import app.balootv.movil.dominio.Plataformas
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.cerebro.idioma.RegionContenido
import app.balootv.cerebro.idioma.TmdbDeLaRegion
import java.time.LocalDate
import java.time.format.DateTimeParseException

// Lo que la app lee de TMDB. Películas y series comparten DTO: TMDB llama `title` o `name`, `release_date` o
// `first_air_date` a lo mismo, y cada uno trae vacío lo del otro.

/** `movie/{id}` o `tv/{id}` con `append_to_response=external_ids,watch/providers` y los créditos (`Reparto.anexo`). */
@JsonClass(generateAdapter = true)
data class TmdbDetalleDto(
    @Json(name = "id") val id: Int,
    @Json(name = "title") val title: String? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "original_title") val originalTitle: String? = null,
    @Json(name = "original_name") val originalName: String? = null,
    @Json(name = "original_language") val originalLanguage: String? = null,
    @Json(name = "release_date") val releaseDate: String? = null,
    @Json(name = "first_air_date") val firstAirDate: String? = null,
    @Json(name = "poster_path") val posterPath: String? = null,
    @Json(name = "backdrop_path") val backdropPath: String? = null,
    @Json(name = "overview") val overview: String? = null,
    @Json(name = "runtime") val runtime: Int? = null,
    @Json(name = "episode_run_time") val episodeRunTime: List<Int>? = null,
    @Json(name = "last_episode_to_air") val lastEpisodeToAir: TmdbEpisodioDto? = null,
    @Json(name = "next_episode_to_air") val nextEpisodeToAir: TmdbEpisodioDto? = null,
    @Json(name = "status") val status: String? = null,
    @Json(name = "in_production") val inProduction: Boolean? = null,
    @Json(name = "number_of_episodes") val numberOfEpisodes: Int? = null,
    @Json(name = "number_of_seasons") val numberOfSeasons: Int? = null,
    @Json(name = "vote_average") val voteAverage: Float? = null,
    @Json(name = "imdb_id") val imdbId: String? = null,
    @Json(name = "external_ids") val externalIds: TmdbExternalIdsDto? = null,
    @Json(name = "watch/providers") val watchProviders: TmdbProveedoresDto? = null,
    @Json(name = "seasons") val seasons: List<TmdbTemporadaResumenDto>? = null,
    @Json(name = "belongs_to_collection") val coleccion: TmdbColeccionRefDto? = null,
    @Json(name = "genres") val genres: List<TmdbGeneroDto>? = null,
    /** Con `append_to_response=credits` (películas). */
    @Json(name = "credits") val credits: TmdbCreditosDto? = null,
    /** Con `append_to_response=aggregate_credits` (series): el reparto de toda la serie. */
    @Json(name = "aggregate_credits") val aggregateCredits: TmdbCreditosDto? = null,
    @Json(name = "created_by") val createdBy: List<TmdbPersonaDto>? = null,
    /** Faltó por red parte de lo de la región ([TmdbDeLaRegion]): sirve para enseñarla, no para guardarla. */
    @Json(name = TmdbDeLaRegion.INCOMPLETA) val incompleta: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class TmdbCreditosDto(
    @Json(name = "cast") val cast: List<TmdbPersonaDto>? = null,
    @Json(name = "crew") val crew: List<TmdbPersonaDto>? = null,
)

/**
 * Una persona de los créditos (`job` solo en el equipo; «Director» es lo que se busca). El personaje va en `character` en
 * una película y en `roles` en el reparto de toda una serie.
 */
@JsonClass(generateAdapter = true)
data class TmdbPersonaDto(
    @Json(name = "id") val id: Int,
    @Json(name = "name") val name: String? = null,
    @Json(name = "profile_path") val profilePath: String? = null,
    @Json(name = "job") val job: String? = null,
    @Json(name = "character") val character: String? = null,
    @Json(name = "roles") val roles: List<TmdbPapelDto>? = null,
)

/** Uno de los papeles de alguien en una serie, con los episodios en los que lo hace. */
@JsonClass(generateAdapter = true)
data class TmdbPapelDto(
    @Json(name = "character") val character: String? = null,
    @Json(name = "episode_count") val episodeCount: Int? = null,
)

@JsonClass(generateAdapter = true)
data class TmdbGeneroDto(@Json(name = "name") val name: String? = null)

/** La colección a la que pertenece una película (`belongs_to_collection`); las series no la traen. */
@JsonClass(generateAdapter = true)
data class TmdbColeccionRefDto(@Json(name = "id") val id: Int)

/** `movie/{id}/keywords`: las palabras clave de una película (las series las traen en `results`, no se piden). */
@JsonClass(generateAdapter = true)
data class TmdbPalabrasClaveDto(@Json(name = "keywords") val keywords: List<TmdbPalabraClaveDto> = emptyList())

@JsonClass(generateAdapter = true)
data class TmdbPalabraClaveDto(@Json(name = "id") val id: Int, @Json(name = "name") val name: String? = null)

/** `collection/{id}`: el nombre de la saga y sus películas, en el orden que TMDB quiera. */
@JsonClass(generateAdapter = true)
data class TmdbColeccionDto(
    @Json(name = "name") val name: String? = null,
    @Json(name = "parts") val parts: List<TmdbResultadoDto> = emptyList(),
)

/** Cada temporada de una serie en la ficha: para casar la numeración de la tele con la de TMDB. */
@JsonClass(generateAdapter = true)
data class TmdbTemporadaResumenDto(
    @Json(name = "season_number") val seasonNumber: Int? = null,
    @Json(name = "episode_count") val episodeCount: Int? = null,
    /** El estreno de la temporada; TMDB la pone a veces antes de fechar los episodios, y otras falta. */
    @Json(name = "air_date") val airDate: String? = null,
)

@JsonClass(generateAdapter = true)
data class TmdbEpisodioDto(
    @Json(name = "runtime") val runtime: Int? = null,
    @Json(name = "air_date") val airDate: String? = null,
    @Json(name = "season_number") val seasonNumber: Int? = null,
    @Json(name = "episode_number") val episodeNumber: Int? = null,
    @Json(name = "name") val name: String? = null,
)

/** `tv/{id}/season/{n}`: los nombres y la duración de cada episodio. */
@JsonClass(generateAdapter = true)
data class TmdbTemporadaDto(
    @Json(name = "episodes") val episodes: List<TmdbEpisodioDto>? = null,
    @Json(name = TmdbDeLaRegion.INCOMPLETA) val incompleta: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class TmdbExternalIdsDto(
    @Json(name = "imdb_id") val imdbId: String? = null,
)

/** `watch/providers`: un bloque por país; la app solo mira el de la región. */
@JsonClass(generateAdapter = true)
data class TmdbProveedoresDto(
    @Json(name = "results") val results: Map<String, TmdbProveedoresPaisDto>? = null,
)

@JsonClass(generateAdapter = true)
data class TmdbProveedoresPaisDto(
    @Json(name = "flatrate") val flatrate: List<TmdbProveedorDto>? = null,
)

@JsonClass(generateAdapter = true)
data class TmdbProveedorDto(
    @Json(name = "provider_id") val providerId: Int,
    @Json(name = "provider_name") val providerName: String? = null,
)

/** `find/{imdb}?external_source=imdb_id`. */
@JsonClass(generateAdapter = true)
data class TmdbFindDto(
    @Json(name = "movie_results") val movieResults: List<TmdbResultadoDto> = emptyList(),
    @Json(name = "tv_results") val tvResults: List<TmdbResultadoDto> = emptyList(),
)

/** `search/multi`: películas, series y personas mezcladas. */
@JsonClass(generateAdapter = true)
data class TmdbBusquedaDto(
    @Json(name = "results") val results: List<TmdbResultadoDto> = emptyList(),
    @Json(name = TmdbDeLaRegion.INCOMPLETA) val incompleta: Boolean? = null,
)

/** Un resultado de `find` o `search/multi`. `media_type` falta en `find`: lo da la lista en la que viene. */
@JsonClass(generateAdapter = true)
data class TmdbResultadoDto(
    @Json(name = "id") val id: Int,
    @Json(name = "media_type") val mediaType: String? = null,
    @Json(name = "title") val title: String? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "original_title") val originalTitle: String? = null,
    @Json(name = "original_name") val originalName: String? = null,
    @Json(name = "release_date") val releaseDate: String? = null,
    @Json(name = "first_air_date") val firstAirDate: String? = null,
    @Json(name = "poster_path") val posterPath: String? = null,
    @Json(name = "backdrop_path") val backdropPath: String? = null,
    @Json(name = "overview") val overview: String? = null,
    @Json(name = "vote_average") val voteAverage: Float? = null,
    @Json(name = "popularity") val popularity: Double? = null,
    @Json(name = "vote_count") val voteCount: Int? = null,
    @Json(name = "adult") val adult: Boolean? = null,
)

fun TmdbDetalleDto.aTitulo(tipo: Tipo, region: RegionContenido = RegionContenido.CASTELLANO): Titulo = Titulo(
    tipo = tipo,
    ids = Ids(tmdb = id, imdb = (externalIds?.imdbId ?: imdbId)?.takeIf { it.isNotBlank() }),
    titulo = title ?: name ?: originalTitle ?: originalName ?: "",
    tituloOriginal = originalTitle ?: originalName,
    idiomaOriginal = originalLanguage?.takeIf { it.isNotBlank() },
    anio = anio(releaseDate ?: firstAirDate),
    cartel = imagen("w342", posterPath),
    fondo = imagen("w780", backdropPath),
    sinopsis = overview?.takeIf { it.isNotBlank() },
    // Las series nuevas traen `episode_run_time` vacío: vale lo que dura el último episodio emitido.
    duracionMin = (runtime ?: episodeRunTime?.firstOrNull() ?: lastEpisodeToAir?.runtime)?.takeIf { it > 0 },
    episodios = numberOfEpisodes.takeIf { tipo == Tipo.SERIE },
    temporadas = numberOfSeasons.takeIf { tipo == Tipo.SERIE },
    notaTmdb = nota(voteAverage),
    plataformas = plataformasDe(region, watchProviders),
    generos = genres.orEmpty().mapNotNull { it.name?.takeIf(String::isNotBlank) },
    reparto = reparto(tipo),
)

/** La fila «Dirección y reparto» con la regla de `:cerebro`; null si la respuesta no trae los créditos de su tipo. */
private fun TmdbDetalleDto.reparto(tipo: Tipo): List<PersonaFicha>? {
    val creditos = (if (tipo == Tipo.SERIE) aggregateCredits else credits) ?: return null
    fun TmdbPersonaDto.personaje() =
        roles?.let { r -> Reparto.personajePrincipal(r.map { PapelDeSerie(it.character, it.episodeCount) }) } ?: character
    fun List<TmdbPersonaDto>?.aCreditos() = orEmpty().map { CreditoTmdb(it.id, it.name, it.profilePath, it.personaje()) }
    val direccion = if (tipo == Tipo.SERIE) createdBy.aCreditos() else creditos.crew.orEmpty().filter { it.job == "Director" }.aCreditos()
    return Reparto.elegir(direccion, creditos.cast.aCreditos(), tipo.fila).map { p ->
        PersonaFicha(
            id = p.id,
            nombre = p.nombre,
            foto = p.foto?.let { "$IMAGENES/w185$it" },
            papel = PapelFicha.valueOf(p.papel.name),
            iniciales = p.iniciales,
            personaje = p.personaje,
        )
    }
}

/** El tipo de `:cerebro` que corresponde. */
val Tipo.fila: TipoFila get() = if (this == Tipo.SERIE) TipoFila.SERIE else TipoFila.PELICULA

/** Cómo va la emisión de una serie, con su ficha (de la misma respuesta) para el aviso. */
fun TmdbDetalleDto.aEmision(region: RegionContenido = RegionContenido.CASTELLANO): SerieEmision {
    val proximo = nextEpisodeToAir?.aEmitido()
    // El estreno de cada temporada (sin la 0, de especiales); si el próximo episodio es el 1 de una, su fecha manda.
    val estrenos = seasons.orEmpty()
        .mapNotNull { t -> t.seasonNumber?.takeIf { it > 0 }?.let { n -> fecha(t.airDate)?.let { n to it } } }
        .toMap() + listOfNotNull(proximo?.takeIf { it.numero == 1 }?.let { p -> p.fecha?.let { p.temporada to it } })
    return SerieEmision(
        enEmision = status in EN_EMISION || inProduction == true,
        ultimoEpisodio = lastEpisodeToAir?.aEmitido(),
        proximoEpisodio = proximo,
        titulo = aTitulo(Tipo.SERIE, region),
        estrenos = estrenos,
    )
}

private val EN_EMISION = setOf("Returning Series", "In Production")

private fun TmdbEpisodioDto.aEmitido(): EpisodioEmitido? = EpisodioEmitido(
    temporada = seasonNumber ?: return null,
    numero = episodeNumber ?: return null,
    nombre = name?.takeIf { it.isNotBlank() },
    fecha = fecha(airDate),
)

private fun fecha(texto: String?): LocalDate? =
    try {
        texto?.let(LocalDate::parse)
    } catch (_: DateTimeParseException) {
        null
    }

/** El primer resultado de `find`, serie antes que película (los ids de IMDb de las series suelen ser series). */
fun TmdbFindDto.aTitulo(imdb: String): Titulo? =
    tvResults.firstOrNull()?.aTitulo(Tipo.SERIE, imdb) ?: movieResults.firstOrNull()?.aTitulo(Tipo.PELICULA, imdb)

/** Películas y series de `search/multi`, sin personas, de más a menos populares. */
fun TmdbBusquedaDto.aTitulos(): List<Titulo> = results
    .mapNotNull { r -> tipoDe(r.mediaType)?.let { r to it } }
    .sortedByDescending { (r, _) -> r.popularity ?: 0.0 }
    .map { (r, tipo) -> r.aTitulo(tipo) }

/**
 * Una lista de un solo tipo (`recommendations`, `trending`, `discover`) en su orden: sin cartel, para adultos o con
 * menos de [votosMinimos] votos, fuera (como `ListaTmdb` de Windows y de la tele).
 */
fun TmdbBusquedaDto.aLista(tipo: Tipo, votosMinimos: Int = 0): List<Titulo> = results
    .filter { it.adult != true && !it.posterPath.isNullOrBlank() && (it.voteCount ?: 0) >= votosMinimos }
    .map { it.aTitulo(tipo) }

fun TmdbResultadoDto.aTitulo(tipo: Tipo, imdb: String? = null): Titulo = Titulo(
    tipo = tipo,
    ids = Ids(tmdb = id, imdb = imdb),
    titulo = title ?: name ?: originalTitle ?: originalName ?: "",
    tituloOriginal = originalTitle ?: originalName,
    anio = anio(releaseDate ?: firstAirDate),
    cartel = imagen("w342", posterPath),
    fondo = imagen("w780", backdropPath),
    sinopsis = overview?.takeIf { it.isNotBlank() },
    notaTmdb = nota(voteAverage),
)

/** Las películas de una colección con su estreno; una fecha vacía o rara es null. */
fun TmdbColeccionDto.aPartes(): List<ParteSaga> = parts.map { ParteSaga(it.aTitulo(Tipo.PELICULA), fecha(it.releaseDate)) }

private fun tipoDe(mediaType: String?): Tipo? = Tipo.entries.firstOrNull { it.tmdb == mediaType }

private fun anio(fecha: String?): Int? = fecha?.take(4)?.toIntOrNull()

private fun imagen(tamano: String, ruta: String?): String? = ruta?.takeIf { it.isNotBlank() }?.let { "$IMAGENES/$tamano$it" }

/** Sin votos TMDB da 0: no es una nota. */
private fun nota(media: Float?): Float? = media?.takeIf { it > 0f }

/** Solo `flatrate` del país de la [region] y solo las de su lista, en su orden. */
private fun plataformasDe(region: RegionContenido, proveedores: TmdbProveedoresDto?): List<Plataforma> {
    val ids = proveedores?.results?.get(region.pais)?.flatrate.orEmpty().map { it.providerId }.toSet()
    return Plataformas.de(region).filter { it.id in ids }
}
