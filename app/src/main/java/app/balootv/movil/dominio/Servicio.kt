package app.balootv.movil.dominio

/**
 * El servicio de seguimiento vinculado en este aparato: uno a la vez (vincular uno desvincula el otro). [clave] es lo
 * que se guarda en la cola de escrituras (`operaciones_pendientes.servicio`).
 */
enum class Servicio(val clave: String, val nombre: String) {
    TRAKT("trakt", "Trakt"),
    SIMKL("simkl", "SIMKL"),
}
