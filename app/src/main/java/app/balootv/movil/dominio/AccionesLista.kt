package app.balootv.movil.dominio

/**
 * Lo que se puede hacer con un título de Mi lista. Hilt entrega `AccionesConCola`: cambia el móvil
 * (`AccionesSoloRoom`) y deja la escritura en la cola de subida a Trakt.
 */
/**
 * Si la cuenta vinculada no deja apuntar [Titulo] en Mi lista. Hoy, SIMKL con lo ya visto o empezado, que guarda un
 * solo estado por título; con Trakt o sin cuenta, nunca.
 */
fun interface NoSeApunta {
    suspend fun es(titulo: Titulo): Boolean
}

interface AccionesLista {
    /** A Mi lista (la lista de seguimiento de Trakt). False si no se apunta porque la cuenta no lo admite ([NoSeApunta]). */
    suspend fun apuntar(titulo: Titulo): Boolean
    suspend fun marcarVisto(titulo: Titulo)
    suspend fun quitar(titulo: Titulo)
}
