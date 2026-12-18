package app.balootv.movil.reproductor

import androidx.media3.common.Player
import javax.inject.Inject
import javax.inject.Singleton

/**
 * El reproductor en marcha, para el servicio de la notificación de medios ([ServicioReproduccion]). Lo pone y lo quita
 * la pantalla del reproductor; fuera de ella no hay ninguno.
 */
@Singleton
class Reproduccion @Inject constructor() {
    @Volatile
    var actual: Player? = null
        private set

    private var alCambiar: ((Player?) -> Unit)? = null

    fun poner(p: Player?) {
        actual = p
        alCambiar?.invoke(p)
    }

    fun observar(f: ((Player?) -> Unit)?) {
        alCambiar = f
    }
}
