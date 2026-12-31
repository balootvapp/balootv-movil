package app.balootv.movil.descargas

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Si la app puede sacar notificaciones (en Android 13 o más, el permiso `POST_NOTIFICATIONS`). */
interface PermisoNotificaciones {
    fun concedido(): Boolean
}

/**
 * Si al pedir una descarga hay que preguntar por las notificaciones, que es donde se ve cómo va: solo desde Android 13, sin el permiso y si
 * no se ha dicho ya que no ([yaDijoQueNo]). La descarga empieza igual, se conteste lo que se conteste.
 */
fun hayQuePedirNotificaciones(sdk: Int, concedido: Boolean, yaDijoQueNo: Boolean): Boolean =
    sdk >= Build.VERSION_CODES.TIRAMISU && !concedido && !yaDijoQueNo

class PermisoAndroid@Inject constructor(@ApplicationContext private val contexto: Context) : PermisoNotificaciones {
    override fun concedido(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(contexto, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(contexto).areNotificationsEnabled()
        }
}
