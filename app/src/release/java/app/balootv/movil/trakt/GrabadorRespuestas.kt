package app.balootv.movil.trakt

import javax.inject.Inject

/** En la firmada no se graba nada: Ajustes no enseña el botón. La de verdad está en `src/debug/`. */
class GrabadorRespuestas @Inject constructor() {
    val disponible = false

    suspend fun grabar(): Int = 0
}
