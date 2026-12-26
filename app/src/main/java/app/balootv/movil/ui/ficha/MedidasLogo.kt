package app.balootv.movil.ui.ficha

/**
 * El tamaño del logotipo del título en la ficha, en dp: lo más grande que cabe en su caja sin deformarse. La caja es
 * más ancha que alta, así que uno muy ancho se queda bajo y uno casi cuadrado no pasa de su alto: ninguno se come la
 * pantalla.
 */
object MedidasLogo {
    /** La caja en el móvil y en la tablet (600 dp de ancho o más). */
    const val ANCHO_MOVIL = 260f
    const val ALTO_MOVIL = 84f
    const val ANCHO_TABLETA = 340f
    const val ALTO_TABLETA = 112f

    /** Nunca más ancho que esta parte de su columna: a su derecha queda aire, como con el nombre escrito. */
    const val PARTE_DE_LA_COLUMNA = 0.8f

    /** Con poco sitio encima (el móvil tumbado), la caja baja hasta aquí y no más. */
    const val ALTO_MINIMO = 40f

    data class Medida(val ancho: Float, val alto: Float)

    /**
     * [proporcion]: ancho entre alto de la imagen. [anchoColumna]: lo que mide la columna del título. [altoLibre]: lo que
     * hay entre los botones de arriba y el pie del título. [tableta]: la ventana tiene ancho de tablet.
     */
    fun de(proporcion: Float, anchoColumna: Float, altoLibre: Float, tableta: Boolean): Medida {
        val p = proporcion.takeIf { it.isFinite() && it > 0f }?.coerceIn(0.2f, 20f) ?: 1f
        val anchoCaja = minOf(if (tableta) ANCHO_TABLETA else ANCHO_MOVIL, anchoColumna * PARTE_DE_LA_COLUMNA)
        val altoCaja = minOf(if (tableta) ALTO_TABLETA else ALTO_MOVIL, altoLibre).coerceAtLeast(ALTO_MINIMO)
        val alto = minOf(altoCaja, anchoCaja / p)
        return Medida(alto * p, alto)
    }
}
