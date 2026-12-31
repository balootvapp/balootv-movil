package app.balootv.movil

import android.content.pm.ActivityInfo

/**
 * La orientación de la app fuera del reproductor (que va siempre en horizontal). En un móvil, vertical fijo: sus
 * pantallas no están hechas para poca altura, y con el giro automático apagado algunos móviles se quedaban tumbados al
 * volver del reproductor. En una tablet (lado corto de 600 dp o más), la que diga el usuario con el bloqueo de giro.
 * Nunca se toca un ajuste del sistema: solo se pide a Android la orientación de esta pantalla.
 */
object Orientacion {
    fun fueraDelReproductor(anchoMinimoDp: Int): Int =
        if (anchoMinimoDp >= 600) ActivityInfo.SCREEN_ORIENTATION_FULL_USER else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
}
