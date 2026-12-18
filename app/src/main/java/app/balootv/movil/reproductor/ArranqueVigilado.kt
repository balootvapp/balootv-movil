package app.balootv.movil.reproductor

/**
 * Una fuente que ya ha cargado vídeo y no saca la primera imagen está rota aunque el reproductor no dé error: un
 * decodificador que acepta el flujo y no devuelve nada deja el círculo de carga para siempre. Se mira cada
 * [SONDEO_MS] con el reloj real, como en la app de la tele (balootv-tele, b3b9ee2 y ee6ac9d):
 *
 * - Un Dolby Vision con capa base (perfil 7 u 8) que aún va por el decodificador de Dolby Vision, con
 *   [DV_CARGADO_MS] cargados y sin imagen en [DV_ESPERA_MS], se reintenta por la capa base ([Veredicto.CAPA_BASE]).
 * - Pasados [ESPERA_MS] con al menos [CARGADO_MIN_MS] por delante, la fuente falla ([Veredicto.FALLO]); si aún cabe
 *   el reintento por la capa base, va antes ese. Con poco cargado es red lenta y se sigue esperando hasta [TOPE_MS].
 *
 * Con la primera imagen, un error que ya atiende el reproductor o un vídeo sin pista de imagen, no hay nada que mirar.
 */
object ArranqueVigilado {
    const val SONDEO_MS = 1_000L
    const val DV_CARGADO_MS = 4_000L
    const val DV_ESPERA_MS = 10_000L
    const val ESPERA_MS = 25_000L
    const val CARGADO_MIN_MS = 10_000L
    const val TOPE_MS = 180_000L

    enum class Veredicto { ESPERAR, CAPA_BASE, FALLO, DEJAR }

    /**
     * [transcurridoMs]: desde que se abrió esta fuente (o su reintento). [cargadoMs]: lo cargado por delante de la
     * posición. [msConDatos]: desde que hubo [DV_CARGADO_MS] cargados, negativo si aún no. [capaBasePosible]: es un
     * Dolby Vision 7 u 8 que todavía no va por la capa base.
     */
    fun evaluar(
        transcurridoMs: Long,
        primeraImagen: Boolean,
        sinVideo: Boolean,
        hayError: Boolean,
        cargadoMs: Long,
        msConDatos: Long,
        capaBasePosible: Boolean,
    ): Veredicto = when {
        hayError || primeraImagen || sinVideo -> Veredicto.DEJAR
        capaBasePosible && msConDatos >= DV_ESPERA_MS -> Veredicto.CAPA_BASE
        transcurridoMs < ESPERA_MS -> Veredicto.ESPERAR
        cargadoMs >= CARGADO_MIN_MS -> if (capaBasePosible) Veredicto.CAPA_BASE else Veredicto.FALLO
        transcurridoMs >= TOPE_MS -> Veredicto.DEJAR
        else -> Veredicto.ESPERAR
    }
}
