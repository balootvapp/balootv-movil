package app.balootv.movil.ui.componentes

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import app.balootv.movil.descargas.hayQuePedirNotificaciones

/**
 * Lo que se llama al pedir una descarga: pregunta por las notificaciones si hace falta ([hayQuePedirNotificaciones]) y no espera la
 * respuesta. Es el único sitio donde se pregunta, nunca al arrancar.
 */
@Composable
fun rememberPermisoAlDescargar(): () -> Unit {
    val actividad = LocalActivity.current
    val pregunta = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    return remember(actividad, pregunta) {
        {
            if (actividad != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val permiso = Manifest.permission.POST_NOTIFICATIONS
                val concedido = ContextCompat.checkSelfPermission(actividad, permiso) == PackageManager.PERMISSION_GRANTED
                // Android dice que conviene explicarlo solo cuando ya se ha dicho que no una vez.
                val yaDijoQueNo = ActivityCompat.shouldShowRequestPermissionRationale(actividad, permiso)
                if (hayQuePedirNotificaciones(Build.VERSION.SDK_INT, concedido, yaDijoQueNo)) pregunta.launch(permiso)
            }
        }
    }
}
