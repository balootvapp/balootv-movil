package app.balootv.movil.reproductor

import android.content.Context
import android.content.Intent
import app.balootv.cerebro.Busqueda
import app.balootv.cerebro.fuentes.Peticion
import app.balootv.cerebro.fuentes.TitulosTmdb
import app.balootv.cerebro.idioma.IdiomaAplicacion
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.reproduccion.EnlaceElegido
import app.balootv.cerebro.reproduccion.EnlacesElegidos
import app.balootv.cerebro.reproduccion.IdiomasDelVideo
import app.balootv.cerebro.textos.Frases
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
    /** En qué idiomas se pidió una descarga. Las de versiones anteriores no lo llevan y son en castellano. Al reproducir no se mira. */
    val idiomaContenido: String? = null,
    val idiomaAplicacion: String? = null,
    /**
     * [urlAddon] no se acaba de elegir. Es el que la persona eligió otra vez y se recuerda ([EnlacesElegidos]): si no abre, se olvida y
     * se busca como siempre.
     */
    val recordado: Boolean = false,
) {
    /** Los de una descarga ([idiomaContenido]). */
    val idiomasPedidos: IdiomasDelVideo
        get() = IdiomasDelVideo(IdiomaContenido.de(idiomaContenido), IdiomaAplicacion.de(idiomaAplicacion))

    fun con(idiomas: IdiomasDelVideo) = copy(idiomaContenido = idiomas.contenido.name, idiomaAplicacion = idiomas.aplicacion.name)

    /** [grupoAnterior] solo en series: una película no tiene capítulo anterior. */
    val grupoDelAnterior: String?
        get() = grupoAnterior.takeIf { serie }

    /** Una por película o por episodio: el punto guardado y la descarga van por ella. */
    val clave: String
        get() = if (serie) "$tmdbId:serie:${episodio?.temporada}:${episodio?.episodio}" else "$tmdbId:peli"

    /** «T1 · E2 · Título» o nada si es película. */
    val subtitulo: String?
        get() = episodio?.let(::enUnaLinea)

    /** Lo mismo del episodio que va después, para «¿Sigues viendo?». */
    val subtituloSiguiente: String?
        get() = siguiente?.let(::enUnaLinea)

    private fun enUnaLinea(e: EpisodioReproducible) =
        listOfNotNull(Frases.formatos.codigoEpisodio(e.temporada, e.episodio), e.titulo).joinToString(" · ")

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
     * La del episodio [e] de la misma serie: sin enlace, y desde donde se dejó si está a medias; el de después lo dice [despues]. [grupo]: el de la
     * fuente con la que se vio este, para seguir con la misma publicación.
     */
    fun paraEpisodio(e: EpisodioReproducible, despues: EpisodioReproducible?, grupo: String? = null) = copy(
        episodio = e, siguiente = despues, posicionMs = null, urlAddon = null, textoFuente = null, ficheroLocal = null,
        subtituloLocal = null, bingeGroup = grupo, grupoAnterior = grupo, recordado = false,
    )

    /** El enlace con el que se pide, si se acaba de elegir a mano. */
    val elegidoAMano: EnlaceElegido?
        get() = urlAddon?.takeIf { !recordado }?.let { EnlaceElegido(it, textoFuente, bingeGroup) }

    /** Con el enlace que se eligió a mano la otra vez para esto mismo, si esta petición no trae ya con qué verse. */
    fun conElegido(elegidos: EnlacesElegidos?, contenido: IdiomaContenido): PeticionReproduccion {
        val e = elegidos?.takeIf { urlAddon == null && ficheroLocal == null }?.de(clave, contenido) ?: return this
        return copy(urlAddon = e.url, textoFuente = e.texto, bingeGroup = e.grupo ?: bingeGroup, recordado = true)
    }

    /** Sin el enlace recordado, para que decida la app. */
    fun sinElRecordado() = if (recordado) copy(urlAddon = null, textoFuente = null, recordado = false) else this

    /**
     * Si [otra], llegada con el reproductor abierto, pide algo distinto de lo que suena: otro título o episodio, o lo
     * mismo desde otro sitio (la descarga en vez de la red, otra fuente elegida). Lo mismo otra vez no corta nada.
     */
    fun esDistintaDe(otra: PeticionReproduccion): Boolean =
        clave != otra.clave || ficheroLocal != otra.ficheroLocal || (otra.urlAddon != null && otra.urlAddon != urlAddon)

    /** Esta con los nombres de episodio de [otra], que ha tardado en llegar: solo si sigue siendo el mismo episodio, y sin tocar nada más. */
    fun conNombresDe(otra: PeticionReproduccion): PeticionReproduccion {
        if (clave != otra.clave) return this
        val suyo = otra.siguiente
        val mismoSiguiente = siguiente != null && suyo != null && siguiente.temporada == suyo.temporada && siguiente.episodio == suyo.episodio
        return copy(episodio = otra.episodio, siguiente = if (mismoSiguiente) suyo else siguiente)
    }

    fun aJson(): String = json.encodeToString(serializer(), this)

    fun intent(contexto: Context): Intent =
        Intent(contexto, ActividadReproductor::class.java).putExtra(EXTRA, aJson())

    companion object {
        const val EXTRA = "peticion"
        private val json = Json { ignoreUnknownKeys = true }
        fun desdeJson(texto: String): PeticionReproduccion = json.decodeFromString(serializer(), texto)
    }
}
