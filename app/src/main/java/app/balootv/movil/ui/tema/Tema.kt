package app.balootv.movil.ui.tema

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp

/**
 * Tokens de movimiento de Material 3 para lo que no es un componente (Cristal §3): el paso entre pantallas (eje X de
 * 30 dp con fundido), el *fade through* entre pestañas y los fundidos. Lo demás lee `MaterialTheme.motionScheme`.
 */
object Movimiento {
    /** `curva.estandar` de M3. */
    val Estandar = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    /** `curva.entrada` (*emphasized decelerate*): para lo que entra. */
    val Entrada = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    const val CORTO = 200
    const val MEDIO = 300
    const val LARGO = 400

    /** El *fade through* entre pestañas (M3): la que sale se apaga en [PESTANA_SALE]; la nueva entra después. */
    const val PESTANA_SALE = 90
    const val PESTANA_ENTRA = 210
    const val ESCALA_PESTANA = 0.92f

    /** Lo que entra y sale en su sitio (el panel centrado de la tablet): de este tamaño al suyo, sin rebote. */
    const val ESCALA_PANEL = 0.94f

    /** Compatibilidad con los fundidos de siempre: 200 ms. */
    const val DURACION = CORTO

    /** Lo que recorre una pantalla en el eje X. */
    val Eje = 30.dp

    fun <T> transicion(duracion: Int = CORTO): FiniteAnimationSpec<T> = tween(duracion, easing = Estandar)

    // Los muelles de `MotionScheme.standard()` (Cristal §3). En material3 1.4 `MotionScheme` aún es interno: los
    // componentes ya lo usan solos; las animaciones propias leen estos, con los mismos valores.
    fun <T> espacialRapido(): SpringSpec<T> = spring(0.9f, 1400f)
    fun <T> espacial(): SpringSpec<T> = spring(0.9f, 700f)
    fun <T> espacialLento(): SpringSpec<T> = spring(0.9f, 300f)
    fun <T> efectosRapido(): SpringSpec<T> = spring(1f, 3800f)
    fun <T> efectos(): SpringSpec<T> = spring(1f, 1600f)
    fun <T> efectosLento(): SpringSpec<T> = spring(1f, 800f)
}

/** Oscuro (por defecto), claro, o lo que diga el sistema: se elige en Ajustes. */
enum class Apariencia { OSCURO, CLARO, SISTEMA }

private fun esquema(p: Paleta): ColorScheme {
    val base = if (p.oscuro) darkColorScheme() else lightColorScheme()
    val tonal = p.translucido.compositeOver(p.superficie)
    return base.copy(
        primary = p.elegido,
        onPrimary = p.sobreElegido,
        primaryContainer = tonal,
        onPrimaryContainer = p.texto,
        secondary = p.texto2,
        onSecondary = p.sobreElegido,
        secondaryContainer = p.texto.copy(alpha = if (p.oscuro) 0.16f else 0.10f).compositeOver(p.superficie),
        onSecondaryContainer = p.texto,
        tertiary = Colores.Acento,
        onTertiary = Colores.SobreAcento,
        background = p.fondo,
        onBackground = p.texto,
        surface = p.fondo,
        onSurface = p.texto,
        surfaceVariant = p.superficieAlta,
        onSurfaceVariant = p.texto2,
        surfaceTint = Color.Transparent,
        surfaceContainerLowest = p.fondo,
        surfaceContainerLow = p.superficie,
        surfaceContainer = p.superficie,
        surfaceContainerHigh = p.superficieAlta,
        surfaceContainerHighest = p.superficieAlta,
        surfaceBright = p.superficieAlta,
        surfaceDim = p.fondo,
        inverseSurface = p.elegido,
        inverseOnSurface = p.sobreElegido,
        outline = p.texto3,
        outlineVariant = p.borde,
        scrim = Color.Black.copy(alpha = 0.55f),
    )
}

/** ¿Va en oscuro con esta [apariencia]? */
@Composable
fun esOscuro(apariencia: Apariencia): Boolean = when (apariencia) {
    Apariencia.OSCURO -> true
    Apariencia.CLARO -> false
    Apariencia.SISTEMA -> isSystemInDarkTheme()
}

/**
 * El tema de BalooTV (Cristal sobre Material 3): `MaterialTheme` (1.4) con colores estáticos (sin color dinámico),
 * Google Sans Flex con la escala de M3 y los radios de la casa; el movimiento, el estándar de M3 (ver [Movimiento]). La onda de Material al
 * tocar, con el color del texto.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemaBalooTV(oscuro: Boolean = true, content: @Composable () -> Unit) {
    val paleta = if (oscuro) PaletaOscura else PaletaClara
    CompositionLocalProvider(LocalPaleta provides paleta, LocalDiseno provides disenoActual()) {
        MaterialTheme(
            colorScheme = esquema(paleta),
            typography = Tipografia.escala,
            shapes = Formas.material,
        ) {
            CompositionLocalProvider(
                LocalTextStyle provides Tipografia.escala.bodyLarge,
                LocalRippleConfiguration provides RippleConfiguration(color = paleta.texto),
                content = content,
            )
        }
    }
}
