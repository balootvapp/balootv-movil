package app.balootv.movil.reproductor

import android.content.Context
import android.content.Intent
import app.balootv.cerebro.Busqueda
import app.balootv.cerebro.fuentes.Peticion
import app.balootv.cerebro.fuentes.TitulosTmdb
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Un episodio, para pasar al siguiente sin volver a la ficha. */
@Serializable
data class EpisodioReproducible(val temporada: Int, val episodio: Int, val titulo: String? = null)

/**
 * Lo que hay que reproducir, tal y como lo pide una pantalla. Sin [urlAddon], el reproductor busca la fuente solo
 * (motor de `:cerebro`); con él, reproduce ese enlace (el elegido en «Cambiar enlace»). Con [ficheroLocal], la
 * descarga: no busca nada.
 */
@Serializable
data class PeticionReproduccion(
    val tmdbId: Int,
    val imdb: String,
    val serie: Boolean,
    val titulo: String,
    val tituloEs: String? = null,
    val tituloMx: String? = null,
    val tituloOriginal: String? = null,
    val anio: Int? = null,
    val duracionMin: Int? = null,
    val anime: Boolean = false,
    val episodio: EpisodioReproducible? = null,
    val siguiente: EpisodioReproducible? = null,
    val fondo: String? = null,
    /** Dónde empezar; null: lo que diga el punto guardado. */
    val posicionMs: Long? = null,
    val urlAddon: String? = null,
    /** El texto del enlace elegido (nombre y fichero): decide el idioma de las pistas sin etiqueta. */
    val textoFuente: String? = null,
    val bingeGroup: String? = null,
    val ficheroLocal: String? = null,
    /** Los subtítulos en castellano guardados con la descarga (SRT), para verlos sin red. */
    val subtituloLocal: String? = null,
    /**
     * El grupo de publicación de la fuente con la que se vio el episodio anterior, cuando se pasó de uno a otro en el
     * reproductor; con él, «Cambiar enlace» puede decir «La misma del capítulo anterior». No cambia al elegir otra fuente.
     */
    val grupoAnterior: String? = null,
) {
    /** [grupoAnterior] solo en series: una película no tiene capítulo anterior. */
    val grupoDelAnterior: String?
        get() = grupoAnterior.takeIf { serie }

    /** Una por película o por episodio: el punto guardado y la descarga van por ella. */
    val clave: String
        get() = if (serie) "$tmdbId:serie:${episodio?.temporada}:${episodio?.episodio}" else "$tmdbId:peli"

    /** «T1 · E2 · Título» o nada si es película. */
    val subtitulo: String?
        get() = episodio?.let { e -> listOfNotNull("T${e.temporada} · E${e.episodio}", e.titulo).joinToString(" · ") }

    fun busqueda() = Busqueda(
        imdb,
        Peticion(
            TitulosTmdb(es = tituloEs ?: titulo, mx = tituloMx, original = tituloOriginal),
            anio,
            episodio?.temporada,
            episodio?.episodio,
            duracionMin,
            anime,
        ),
    )

    /**
     * La del episodio [e] de la misma serie: sin enlace, sin punto; el de después lo dice [despues]. [grupo]: el de la
     * fuente con la que se vio este, para seguir con la misma publicación.
     */
    fun paraEpisodio(e: EpisodioReproducible, despues: EpisodioReproducible?, grupo: String? = null) = copy(
        episodio = e, siguiente = despues, posicionMs = 0, urlAddon = null, textoFuente = null, ficheroLocal = null,
        subtituloLocal = null, bingeGroup = grupo, grupoAnterior = grupo,
    )

    /**
     * Si [otra], llegada con el reproductor abierto, pide algo distinto de lo que suena: otro título o episodio, o lo
     * mismo desde otro sitio (la descarga en vez de la red, otra fuente elegida). Lo mismo otra vez no corta nada.
     */
    fun esDistintaDe(otra: PeticionReproduccion): Boolean =
        clave != otra.clave || ficheroLocal != otra.ficheroLocal || (otra.urlAddon != null && otra.urlAddon != urlAddon)

    fun aJson(): String = json.encodeToString(serializer(), this)

    fun intent(contexto: Context): Intent =
        Intent(contexto, ActividadReproductor::class.java).putExtra(EXTRA, aJson())

    companion object {
        const val EXTRA = "peticion"
        private val json = Json { ignoreUnknownKeys = true }
        fun desdeJson(texto: String): PeticionReproduccion = json.decodeFromString(serializer(), texto)
    }
}
