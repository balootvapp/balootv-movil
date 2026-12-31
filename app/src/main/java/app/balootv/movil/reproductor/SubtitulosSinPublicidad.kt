package app.balootv.movil.reproductor

import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.SubtitleView
import app.balootv.cerebro.reproduccion.PublicidadSubtitulos

/**
 * Pinta los subtítulos en [vista] sin las líneas vacías, que dejaban un recuadro negro, ni las que no son de la película
 * («Ripeado y Subido por…» y la web que lo firma): algunas copias las meten en los forzados, que se ponen solos con el audio en castellano. La vista de
 * subtítulos propia del PlayerView se oculta; el reproductor no se envuelve (la vista dejaría de ver la imagen).
 */
@OptIn(UnstableApi::class)
class SubtitulosSinPublicidad(private val vista: SubtitleView) : Player.Listener {

    init {
        vista.setUserDefaultStyle()
        vista.setUserDefaultTextSize()
    }

    private var cues: List<Cue> = emptyList()

    /** Hasta dónde llega por abajo la cabecera de los controles, en píxeles de la pantalla; 0 si no se ve. */
    var cabecera: Int = 0
        set(valor) {
            if (field == valor) return
            field = valor
            pintar()
        }

    override fun onCues(cueGroup: CueGroup) {
        cues = cueGroup.cues.filterNot(::sobra)
        pintar()
    }

    private fun pintar() = vista.setCues(runCatching { colocados() }.getOrDefault(cues))

    /** Los de arriba, debajo de la cabecera mientras se ve: encima no se leía ni el título ni el subtítulo. */
    private fun colocados(): List<Cue> {
        if (cabecera <= 0 || vista.height <= 0) return cues
        val antes = cues.map(::altura)
        val ahora = bajoLaCabecera(antes, (cabecera - vista.top) / vista.height.toFloat())
        return cues.mapIndexed { i, c ->
            val linea = ahora[i]
            if (linea == null || linea == antes[i]) c
            else c.buildUpon().setLine(linea, Cue.LINE_TYPE_FRACTION).setLineAnchor(Cue.ANCHOR_TYPE_START).build()
        }
    }

    /** A qué altura va, de 0 (arriba) a 1; null si no lo dice y va abajo, donde siempre. */
    private fun altura(c: Cue): Float? = when {
        c.line == Cue.DIMEN_UNSET -> null
        c.lineType == Cue.LINE_TYPE_FRACTION -> c.line
        c.line >= 0 -> c.line * RENGLON
        else -> null
    }

    // Un fallo del filtro nunca puede cerrar la app ni dejar la película sin subtítulos: ante la duda, se pinta.
    private fun sobra(c: Cue): Boolean =
        runCatching { c.text?.toString()?.let { PublicidadSubtitulos.vacia(it) || PublicidadSubtitulos.es(it) } ?: false }.getOrDefault(false)

    companion object {
        /** Lo que ocupa un renglón cuando el subtítulo cuenta la altura en renglones. */
        private const val RENGLON = 0.06f

        /** Las [alturas] con las que caen bajo la [cabecera] bajadas a la vez, para que sigan igual de separadas. */
        internal fun bajoLaCabecera(alturas: List<Float?>, cabecera: Float): List<Float?> {
            val primera = alturas.filterNotNull().minOrNull() ?: return alturas
            if (primera >= cabecera) return alturas
            return alturas.map { if (it != null && it < cabecera) it + (cabecera - primera) else it }
        }
    }
}
