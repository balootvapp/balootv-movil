package app.balootv.movil.dominio

import app.balootv.cerebro.textos.Frases

/** Una palabra clave de TMDB (`movie/{id}/keywords`). */
data class PalabraClave(val id: Int, val nombre: String?)

/**
 * C6 (`compartido/poscreditos.json`): si TMDB dice que hay escena durante o después de los créditos, igual que la tele.
 * Solo en positivo: que TMDB no la tenga no dice que no haya.
 */
object Poscreditos {

    /** Por id y, si no cuadra, por el nombre: durante (179431), después (179430) o las dos; ninguna, null. */
    fun texto(palabras: List<PalabraClave>): String? {
        val durante = palabras.any { it.id == DURANTE || it.nombre == "duringcreditsstinger" }
        val despues = palabras.any { it.id == DESPUES || it.nombre == "aftercreditsstinger" }
        return when {
            durante && despues -> Frases.ficha.escenasDuranteYDespues
            despues -> Frases.ficha.escenaPoscreditos
            durante -> Frases.ficha.escenaDurante
            else -> null
        }
    }

    private const val DESPUES = 179430
    private const val DURANTE = 179431
}
