package app.balootv.movil

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import app.balootv.cerebro.catalogo.LogosPlataforma
import app.balootv.movil.ui.componentes.LocalLogos
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.balootv.movil.preferencias.AlmacenPreferencias
import app.balootv.movil.preferencias.Preferencias
import app.balootv.movil.ui.tema.esOscuro
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dagger.hilt.android.AndroidEntryPoint
import app.balootv.movil.ui.AppBalooTV
import app.balootv.movil.ui.Ruta
import app.balootv.movil.ui.tema.TemaBalooTV
import javax.inject.Inject

/**
 * Única actividad (`singleTop`): el tema (oscuro, claro o el del sistema, según Ajustes) y la navegación. En la debug, recoge el estado forzado por
 * `revisar-pantalla`. La ficha del extra `balootv.ficha` (capturas y notificaciones de descargas) llega al arrancar o, con
 * la app ya abierta, por [onNewIntent], sin abrir otra actividad.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var estadoForzado: EstadoForzado
    @Inject lateinit var preferencias: AlmacenPreferencias
    @Inject lateinit var logos: LogosPlataforma

    /** La ficha (o Descargas, desde su notificación) que falta por abrir; la navegación la abre y la vacía. */
    private var fichaPedida by mutableStateOf<Ruta?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        requestedOrientation = Orientacion.fueraDelReproductor(resources.configuration.smallestScreenWidthDp)
        estadoForzado.valor = EstadoForzado.leer(intent.getStringExtra(EstadoForzado.EXTRA), BuildConfig.DEBUG)
        // Al recrearse (giro, letra) el intent sigue trayendo la ficha, y el navegador ya la tiene.
        if (savedInstanceState == null) fichaPedida = pedida(intent)
        setContent {
            val prefs by preferencias.preferencias.collectAsStateWithLifecycle(Preferencias())
            val oscuro = esOscuro(prefs.apariencia)
            // Iconos de las barras del sistema según el tema: claros sobre oscuro, oscuros sobre claro.
            DisposableEffect(oscuro) {
                val estilo = if (oscuro) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = estilo, navigationBarStyle = estilo)
                onDispose {}
            }
            CompositionLocalProvider(LocalLogos provides logos) {
                TemaBalooTV(oscuro) { AppBalooTV(fichaPedida, onFichaAbierta = { fichaPedida = null }) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pedida(intent)?.let { fichaPedida = it }
    }

    private fun pedida(intent: Intent): Ruta? =
        if (intent.getBooleanExtra(EXTRA_DESCARGAS, false)) Ruta.Descargas
        else EstadoForzado.leerFicha(intent.getStringExtra(EstadoForzado.EXTRA_FICHA))

    companion object {
        /** Desde las notificaciones de Descargas: abre esa pestaña. */
        const val EXTRA_DESCARGAS = "balootv.descargas"
    }
}
