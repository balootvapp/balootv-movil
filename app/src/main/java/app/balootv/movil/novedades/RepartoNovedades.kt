package app.balootv.movil.novedades

import kotlin.math.min

/**
 * Lo que mide, en dp, lo que lleva la tarjeta de novedades además de la imagen, con la letra que haya: el hueco entero
 * para la tarjeta ([alto]), el ancho que la imagen puede ocupar dentro de ella ([ancho]), el rótulo de arriba, el
 * título y la línea más altos de todos los pasos (el título puede ir en dos renglones) y el botón.
 */
data class MedidasNovedades(
    val alto: Float,
    val ancho: Float,
    val rotulo: Float,
    val titulo: Float,
    val linea: Float,
    val boton: Float,
    val puntos: Boolean,
)

/** Lo que mide la imagen de una tarjeta, en dp. */
data class TamanoImagen(val ancho: Float, val alto: Float)

/** Cuánto sitio queda para la imagen en la tarjeta de novedades y si la lleva. Sin Android, para probarlo. */
object RepartoNovedades {
    /** La imagen del móvil mide 320 × 264; la de la tablet, 16:9. */
    const val PROPORCION_MOVIL = 320f / 264f
    const val PROPORCION_TABLET = 16f / 9f

    /** Con menos alto que este no se distingue lo que enseña: la tarjeta va solo con texto. */
    const val ALTO_MINIMO = 140f

    const val MARGEN = 22f
    const val HUECO = 16f
    const val HUECO_PASO = 8f
    const val BAJO_IMAGEN = 4f
    const val PUNTO = 6f

    /** Por los redondeos a píxeles de cada pieza. */
    private const val HOLGURA = 4f

    /** Lo de la tarjeta que no es la imagen: márgenes, rótulo, huecos, título, línea, puntos y botón. */
    fun resto(m: MedidasNovedades): Float =
        MARGEN * 2 + m.rotulo + HUECO +
            HUECO_PASO + BAJO_IMAGEN + HUECO_PASO + m.titulo + HUECO_PASO + m.linea +
            (if (m.puntos) HUECO + PUNTO else 0f) + HUECO + m.boton + HOLGURA

    /**
     * La imagen, entera y con su [proporcion]: a todo el ancho si cabe y, si no, más pequeña, hasta el alto que queda.
     * Nada si no quedan [ALTO_MINIMO] (un móvil tumbado): las novedades van entonces solo con texto.
     */
    fun imagen(m: MedidasNovedades, proporcion: Float): TamanoImagen? {
        val alto = min(m.alto - resto(m), m.ancho / proporcion)
        if (alto < ALTO_MINIMO) return null
        return TamanoImagen(alto * proporcion, alto)
    }
}
