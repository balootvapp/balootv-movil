package app.balootv.movil.descargas

import app.balootv.movil.datos.entidades.DescargaEntidad

/**
 * Qué hacer con una descarga a medio preparar (buscando fuente, resolviendo en el servicio, guardando cartel y subtítulos)
 * al volver a mirar su fila: mientras tanto el usuario pudo pausarla, borrarla o elegir otra fuente, y eso manda.
 */
enum class Preparacion {
    /** Sigue bajando con la misma fuente: se apunta lo hecho y se sigue. */
    SEGUIR,

    /** Pausada (o fallida) o con otra fuente elegida: se deja como esté, sin apuntar nada encima. */
    DEJAR,

    /** Borrada: se va también su carpeta. */
    BORRAR_CARPETA;

    companion object {
        /** [ahora] es la fila tal como está; [fuente], la URL del addon con la que se estaba preparando (null: aún ninguna). */
        fun de(ahora: DescargaEntidad?, fuente: String?): Preparacion = when {
            ahora == null -> BORRAR_CARPETA
            ahora.estado != EstadoDescarga.BAJANDO.name -> DEJAR
            fuente != null && ahora.urlAddon != fuente -> DEJAR
            else -> SEGUIR
        }
    }
}
