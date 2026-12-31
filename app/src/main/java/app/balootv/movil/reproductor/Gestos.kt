package app.balootv.movil.reproductor

/**
 * Las cuentas de los gestos del reproductor, sin Android: a qué lado cae un toque, si un arrastre empieza lejos de
 * los bordes (donde el sistema tiene sus gestos) y cuánto cambia el brillo o el volumen.
 */
object Gestos {

    enum class Lado { IZQUIERDA, DERECHA }

    fun lado(x: Float, ancho: Float): Lado = if (x < ancho / 2) Lado.IZQUIERDA else Lado.DERECHA

    /**
     * ¿Vale un arrastre que empieza en ([x], [y])? Fuera de una franja de [margen] en los cuatro bordes: arriba y abajo
     * están las barras del sistema y a los lados el gesto de volver.
     */
    fun arrastreValido(x: Float, y: Float, ancho: Float, alto: Float, margen: Float): Boolean =
        x > margen && x < ancho - margen && y > margen && y < alto - margen

    /** El nivel (0–1) tras arrastrar [dy] píxeles (hacia arriba, negativo): toda la subida en el 80 % del alto. */
    fun nivel(actual: Float, dy: Float, alto: Float): Float =
        if (alto <= 0) actual else (actual - dy / (alto * 0.8f)).coerceIn(0f, 1f)

    /** «1:02:05» o «2:05». */
    fun tiempo(ms: Long): String {
        val s = (ms.coerceAtLeast(0) / 1000)
        val h = s / 3600
        val m = (s % 3600) / 60
        val seg = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, seg) else "%d:%02d".format(m, seg)
    }
}
