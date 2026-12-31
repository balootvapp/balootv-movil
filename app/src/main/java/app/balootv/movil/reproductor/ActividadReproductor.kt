package app.balootv.movil.reproductor

import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import app.balootv.movil.ui.tema.EnElIdiomaEnUso
import app.balootv.movil.ui.tema.TemaBalooTV

/**
 * La pantalla del reproductor: siempre en horizontal y a pantalla completa (Manifest), con la pantalla encendida
 * mientras suena. Atrás guarda el punto y cierra. Al irse a segundo plano, pausa; la notificación de medios
 * ([ServicioReproduccion]) sigue mientras la pantalla exista.
 */
@AndroidEntryPoint
class ActividadReproductor : ComponentActivity() {

    private val vm: ReproductorViewModel by viewModels()
    private var controlador: ListenableFuture<MediaController>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // El vídeo también bajo la muesca (desde Android 9; antes no hay muesca que pedir).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        ocultarBarras()
        setContent {
            TemaBalooTV { EnElIdiomaEnUso {
                PantallaReproductor(
                    vm = vm,
                    onSalir = {
                        vm.salir()
                        finish()
                    },
                    onFuentes = {
                        vm.salir()
                        startActivity(
                            Intent(this, app.balootv.movil.MainActivity::class.java)
                                .putExtra(app.balootv.movil.MainActivity.EXTRA_FUENTES, true)
                                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                        )
                        finish()
                    },
                    onPantallaEncendida = { encendida ->
                        if (encendida) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    },
                )
            } }
        }
        // Conectarse al servicio lo arranca: así hay notificación de medios y botones de auriculares.
        controlador = MediaController.Builder(this, SessionToken(this, ComponentName(this, ServicioReproduccion::class.java)))
            .buildAsync()
    }

    /** Otra petición con esta pantalla abierta: la de ahora guarda su punto y suena la nueva. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val texto = intent.getStringExtra(PeticionReproduccion.EXTRA) ?: return
        runCatching { PeticionReproduccion.desdeJson(texto) }.getOrNull()?.let(vm::nuevaPeticion)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) ocultarBarras()
    }

    override fun onStart() {
        super.onStart()
        vm.enSegundoPlano(false)
    }

    override fun onStop() {
        super.onStop()
        if (isChangingConfigurations) return
        vm.enSegundoPlano(true)
        vm.pausar()
    }

    override fun onDestroy() {
        controlador?.let(MediaController::releaseFuture)
        controlador = null
        super.onDestroy()
    }

    private fun ocultarBarras() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}
