package app.balootv.movil.reproductor

/**
 * Lo que la app decodifica por su cuenta, sin el decodificador del móvil: el MPEG-4 Parte 2 de los DivX y Xvid
 * antiguos. Muchos móviles solo traen el de Android, que no admite su perfil avanzado (fotogramas B) y falla al
 * empezar; el propio ([RenderizadorMpeg4], FFmpeg) puede con todos y para estos vídeos pequeños sobra potencia.
 * Lo demás (H.264, HEVC, Dolby Vision…) sigue con el decodificador del móvil.
 */
object ImagenPorSoftware {
    const val MPEG4 = "video/mp4v-es"

    fun atiende(mime: String?): Boolean = mime.equals(MPEG4, ignoreCase = true)
}

/** Qué hacer cuando el decodificador de imagen no puede con lo que suena. */
object TrasFalloImagen {
    enum class Accion {
        /** Buscar otra vez sin 4K ni Dolby Vision (una vez): lo que cualquier móvil puede. */
        PRUDENTE,
        /** Saltar a la fuente siguiente sin la que falló: repetir la búsqueda daría la misma. */
        OTRA_FUENTE,
        /** No hay a dónde ir (lo descargado): se dice qué pasa. */
        RENDIRSE,
    }

    /** [alto] y [dolbyVision] son los del vídeo que falló; [alto] null si no se sabe. */
    fun accion(alto: Int?, dolbyVision: Boolean, yaPrudente: Boolean, local: Boolean): Accion = when {
        local -> Accion.RENDIRSE
        !yaPrudente && (alto == null || alto > ALTO_PRUDENTE || dolbyVision) -> Accion.PRUDENTE
        else -> Accion.OTRA_FUENTE
    }

    /** [local]: lo que falla es una descarga, que no tiene lista de enlaces: no se manda a elegir otro. */
    fun texto(hayOtras: Boolean, local: Boolean = false): String =
        if (local) "Este dispositivo no puede reproducir el vídeo de esta descarga."
        else if (hayOtras) "Este dispositivo no puede reproducir el vídeo. Elige otro enlace."
        else "Este dispositivo no puede reproducir el vídeo. No hay otro enlace para este título."

    /** El alto que deja pasar la búsqueda prudente (`CapacidadesAparato.prudentes`). */
    private const val ALTO_PRUDENTE = 1080
}
