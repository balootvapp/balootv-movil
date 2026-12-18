package app.balootv.movil.dominio

import kotlinx.serialization.Serializable

/** Película o serie, con el nombre que le da cada servicio en sus rutas. */
@Serializable
enum class Tipo(val tmdb: String, val trakt: String) {
    PELICULA("movie", "movies"),
    SERIE("tv", "shows"),
}

/**
 * Los ids de un título. `tmdb` puede faltar en lo que llega de Trakt: entonces la clave sale del de Trakt.
 */
@Serializable
data class Ids(val tmdb: Int?, val imdb: String? = null, val trakt: Int? = null) {
    val clave: String get() = tmdb?.let { "tmdb:$it" } ?: "trakt:$trakt"
}

/** Una plataforma de streaming de TMDB; `logo` es la ruta de TMDB (`/rK1K….png`). */
@Serializable
data class Plataforma(val id: Int, val nombre: String, val logo: String) {
    val logoUrl: String get() = "$IMAGENES/w92$logo"
}

/** Las ocho plataformas de España, en el orden de preferencia de la tele (`ConfigCatalogo.kt`). */
object Plataformas {
    val todas = listOf(
        Plataforma(8, "Netflix", "/rK1KljqmbvO9HQa1PBFLILWah72.png"),
        Plataforma(119, "Prime Video", "/gMZdpavHmxFNnLpMHwVxfqeux2g.png"),
        Plataforma(337, "Disney+", "/5eZ872CghnHFLB1j8grszbrx0dx.png"),
        Plataforma(1899, "HBO Max", "/skypuy7SXuugIQeYg0IglmzoKaS.png"),
        Plataforma(350, "Apple TV+", "/9icYBfYFcwgCbky5VdGUIKJ4C5i.png"),
        Plataforma(2241, "Movistar Plus+", "/53JKjrhdG4z8DQ4pfdbHoAgPWeO.png"),
        Plataforma(1773, "SkyShowtime", "/ube1pVpP3FklRkeyQjlDkkC3tL2.png"),
        Plataforma(63, "Filmin", "/pQ3G3Ts5SWjy3Ds4Y6QZWoZFAKJ.png"),
    )

    private val porIds = todas.associateBy { it.id }

    fun porId(id: Int): Plataforma? = porIds[id]
}

/**
 * Un título tal y como lo enseña la app, en castellano. `cartel` y `fondo` son URLs completas (w342 y w780).
 * Se guarda en Room como JSON, así que cambiar un campo es cambiar la caché.
 */
@Serializable
data class Titulo(
    val tipo: Tipo,
    val ids: Ids,
    val titulo: String,
    val tituloOriginal: String? = null,
    val anio: Int? = null,
    val cartel: String? = null,
    val fondo: String? = null,
    val sinopsis: String? = null,
    val duracionMin: Int? = null,
    val episodios: Int? = null,
    val temporadas: Int? = null,
    val notaTmdb: Float? = null,
    val plataformas: List<Plataforma> = emptyList(),
    /** Los géneros de TMDB en castellano, en su orden; null en lo guardado antes de tenerlos y en las búsquedas. */
    val generos: List<String>? = null,
    /** El idioma original de TMDB («ja», «en»…); null en lo guardado antes de tenerlo y en las búsquedas. */
    val idiomaOriginal: String? = null,
    /**
     * La fila «Dirección y reparto» (`Reparto` de `:cerebro`); null en lo guardado antes de tenerla (se pide otra vez) y
     * en las búsquedas; vacía si TMDB no tiene a nadie que enseñar.
     */
    val reparto: List<PersonaFicha>? = null,
) {
    val clave: String get() = "${tipo.name}:${ids.clave}"

    companion object {
        /** Lo poco que se sabe de un título sin ficha de TMDB: sin cartel, sin plataformas. */
        fun minimo(tipo: Tipo, ids: Ids, titulo: String, anio: Int?): Titulo = Titulo(tipo, ids, titulo, anio = anio)
    }
}

/** Por qué sale alguien en «Dirección y reparto»: [etiqueta] es la segunda línea bajo su nombre (null en el reparto). */
@Serializable
enum class PapelFicha(val etiqueta: String?) {
    DIRECCION("Dirección"),
    CREACION("Creación"),
    REPARTO(null),
}

/** Una persona de la fila «Dirección y reparto»: [foto] es la URL pequeña (w185) o null, y entonces van [iniciales]. */
@Serializable
data class PersonaFicha(val id: Int, val nombre: String, val foto: String?, val papel: PapelFicha, val iniciales: String)

const val IMAGENES = "https://image.tmdb.org/t/p"
