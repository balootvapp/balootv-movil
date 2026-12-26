package app.balootv.movil.actualizador

// Como en la app de Android TV (actualizador/Actualizador.kt y AvisoActualizacion.kt): lo puro, para JVM.

/** Cuándo una actualización que se paró por el permiso de instalar sigue sola. */
object Reanudacion {
    fun toca(pendiente: String?, ofrecida: String, puedeInstalar: Boolean): Boolean = puedeInstalar && pendiente != null && pendiente == ofrecida
}

/** «Ahora no» vale para esa versión durante [DIAS] días; una versión más nueva se avisa enseguida. */
object Aplazamiento {
    const val DIAS = 3

    fun vigente(version: String?, desde: Long?, ofrecida: String, ahora: Long): Boolean =
        version == ofrecida && desde != null && ahora - desde < DIAS * 24L * 3600_000L
}
