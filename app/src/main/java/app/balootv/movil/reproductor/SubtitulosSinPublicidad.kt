package app.balootv.movil.reproductor

import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.SubtitleView
import app.balootv.cerebro.reproduccion.PublicidadSubtitulos

/**
 * Pinta los subtítulos en [vista] sin las líneas que no son de la película («Ripeado y Subido por…» y
 * la web que lo firma): algunas copias las meten en los forzados, que se ponen solos con el audio en castellano. La vista de
 * subtítulos propia del PlayerView se oculta; el reproductor no se envuelve (la vista dejaría de ver la imagen).
 */
@OptIn(UnstableApi::class)
class SubtitulosSinPublicidad(private val vista: SubtitleView) : Player.Listener {

    init {
        vista.setUserDefaultStyle()
        vista.setUserDefaultTextSize()
    }

    override fun onCues(cueGroup: CueGroup) {
        vista.setCues(cueGroup.cues.filterNot(::esPublicidad))
    }

    // Un fallo del filtro nunca puede cerrar la app ni dejar la película sin subtítulos: ante la duda, se pinta.
    private fun esPublicidad(c: Cue): Boolean =
        runCatching { c.text?.let { PublicidadSubtitulos.es(it.toString()) } ?: false }.getOrDefault(false)
}
