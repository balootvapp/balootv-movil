package app.balootv.movil.dominio

/**
 * Lo que se puede hacer con un título de Mi lista. Hilt entrega `AccionesConCola`: cambia el móvil
 * (`AccionesSoloRoom`) y deja la escritura en la cola de subida a Trakt.
 */
interface AccionesLista {
    /** A Mi lista (la lista de seguimiento de Trakt). */
    suspend fun apuntar(titulo: Titulo)
    suspend fun marcarVisto(titulo: Titulo)
    suspend fun quitar(titulo: Titulo)
}
