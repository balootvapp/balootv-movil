package app.balootv.movil.ui.componentes

import android.app.ActivityManager
import android.app.UiModeManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.LocalPaleta
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Texto

/**
 * Lo que pasa por debajo de las barras de cristal: cada pantalla marca su contenido con [fuenteCristal] y las barras
 * fijas lo desenfocan con [cristalBarra]. Una sola para la app; sin ella (vistas previas) las barras van opacas.
 */
val LocalCristal = staticCompositionLocalOf<HazeState?> { null }

/**
 * El contenido que se verá desenfocado debajo de las barras. No va en nada que esté dentro de una barra. La escena va
 * en [capa] 0 y el contenido de la pantalla encima, en 1.
 */
@Composable
fun Modifier.fuenteCristal(capa: Float = 1f): Modifier {
    val estado = LocalCristal.current ?: return this
    return hazeSource(estado, zIndex = capa)
}

/**
 * Cristal de las barras fijas (Cristal §5, `DESIGN.md`): desenfoque real de 22 dp de lo que pasa por debajo, con el
 * relleno de la paleta encima. Solo en lo que no se mueve: barra de navegación, barra superior, raíl y la barra quieta
 * del reproductor. Sin estado (vistas previas, o [rememberCristalOpaco]), el relleno opaco.
 */
@Composable
fun Modifier.cristalBarra(): Modifier {
    val p = LocalPaleta.current
    // Opaco del todo: al 96 % el título blanco de la ficha se transparentaba por debajo.
    val estado = LocalCristal.current ?: return background(p.cristal.copy(alpha = 1f))
    return hazeEffect(
        estado,
        HazeStyle(
            backgroundColor = p.fondo,
            tints = listOf(HazeTint(p.cristal)),
            blurRadius = 22.dp,
            noiseFactor = 0f,
        ),
    )
}

/**
 * ¿Las barras van opacas en vez de en cristal? Con Android 11 o anterior (sin desenfoque en tiempo real), ahorro de
 * batería, un aparato de gama baja o «más contraste» del sistema. Android no tiene «reducir transparencia» propio.
 */
fun cristalOpaco(sdk: Int, ahorroBateria: Boolean, gamaBaja: Boolean, contrasteAlto: Boolean): Boolean =
    sdk < Build.VERSION_CODES.S || ahorroBateria || gamaBaja || contrasteAlto

/** El contraste de Android 14 (`UiModeManager.getContrast`, de -1 a 1): el medio (0,5) y el alto cuentan como «más». */
fun contrasteAltoDe(contraste: Float): Boolean = contraste >= 0.5f

/**
 * [cristalOpaco] para este aparato, al día: el ahorro de batería y el contraste se pueden cambiar con la app abierta.
 * Quien da [LocalCristal] no lo da (null) cuando es verdadero, y las barras pintan su relleno opaco.
 */
@Composable
fun rememberCristalOpaco(): Boolean {
    val contexto = LocalContext.current
    val energia = remember { contexto.getSystemService(PowerManager::class.java) }
    val gamaBaja = remember { contexto.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true }
    var ahorro by remember { mutableStateOf(energia?.isPowerSaveMode == true) }
    var contraste by remember { mutableStateOf(contrasteActual(contexto)) }
    DisposableEffect(contexto) {
        val receptor = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { ahorro = energia?.isPowerSaveMode == true }
        }
        ContextCompat.registerReceiver(
            contexto, receptor, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        val modo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) contexto.getSystemService(UiModeManager::class.java) else null
        val oyente = if (modo != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            UiModeManager.ContrastChangeListener { contraste = it }.also { modo.addContrastChangeListener(ContextCompat.getMainExecutor(contexto), it) }
        } else {
            null
        }
        onDispose {
            contexto.unregisterReceiver(receptor)
            if (oyente != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) modo?.removeContrastChangeListener(oyente)
        }
    }
    return cristalOpaco(Build.VERSION.SDK_INT, ahorro, gamaBaja, contrasteAltoDe(contraste))
}

private fun contrasteActual(contexto: Context): Float =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) contexto.getSystemService(UiModeManager::class.java)?.contrast ?: 0f else 0f

/**
 * Translúcido sin desenfoque (Cristal §5): el relleno y el borde de luz del cristal, para tarjetas, chips y píldoras
 * sobre la escena. Más opaco cuanto más texto lleva: con [conTexto], un punto más.
 */
@Composable
fun Modifier.translucido(forma: Shape, conTexto: Boolean = false): Modifier {
    val p = LocalPaleta.current
    val relleno = if (conTexto) p.translucido.copy(alpha = (p.translucido.alpha * 1.4f).coerceAtMost(0.9f)) else p.translucido
    return background(relleno, forma).border(BorderStroke(1.dp, p.borde), forma)
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10)
@Composable
private fun VistaTranslucido() = TemaBalooTV {
    Box(Modifier.padding(16.dp).translucido(RoundedCornerShape(Formas.Tarjeta)).padding(20.dp)) {
        Texto("Translúcido", color = Colores.Texto)
    }
}
