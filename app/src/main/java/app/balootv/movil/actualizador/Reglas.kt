package app.balootv.movil.actualizador

// Traído de la tele (balootv-tele 83adc32, actualizador/Actualizador.kt y AvisoActualizacion.kt): lo puro, para JVM.

/** Cuándo una actualización que se paró por el permiso de instalar sigue sola. */
object Reanudacion {
    fun toca(pendiente: String?, ofrecida: String, puedeInstalar: Boolean): Boolean = puedeInstalar && pendiente != null && pendiente == ofrecida
}

/** «Más tarde» vale para esa versión durante [DIAS] días; una versión más nueva se avisa enseguida. */
object Aplazamiento {
    const val DIAS = 3

    fun vigente(version: String?, desde: Long?, ofrecida: String, ahora: Long): Boolean =
        version == ofrecida && desde != null && ahora - desde < DIAS * 24L * 3600_000L
}

/**
 * Las notas de GitHub vienen en Markdown: basta la primera línea con texto que no sea un título, sin las marcas
 * de código (`` ` ``) ni de negrita, que en pantalla saldrían tal cual.
 */
fun lineaDeNotas(notas: String): String? =
    notas.lines().map { it.trim() }.filterNot { it.startsWith("#") }
        .map { it.trimStart('-', '*', ' ').replace("`", "").replace("**", "").replace("__", "").trim() }
        .firstOrNull { it.isNotBlank() }
