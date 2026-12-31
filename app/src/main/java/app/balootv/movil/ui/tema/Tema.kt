package app.balootv.movil.ui.tema

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import app.balootv.cerebro.ajustes.EscalaLetra
import app.balootv.cerebro.ajustes.TamanoDescripcion
import app.balootv.cerebro.ajustes.TamanoLetra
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

    /** El *fade through* entre pestañas (M3): la que sale se apaga en [PESTANA_SALE]; la nueva entra después. */
    const val PESTANA_SALE = 90
    const val PESTANA_ENTRA = 210
    const val ESCALA_PESTANA = 0.92f

    /** Lo que entra y sale en su sitio (el panel centrado de la tablet): de este tamaño al suyo, sin rebote. */
    const val ESCALA_PANEL = 0.94f

    /** Lo que recorre una pantalla en el eje X. */
    val Eje = 30.dp

    fun <T> transicion(duracion: Int = CORTO): FiniteAnimationSpec<T> = tween(duracion, easing = Estandar)

    // Los muelles de `MotionScheme.standard()` (Cristal §3). En material3 1.4 `MotionScheme` aún es interno: los
    // componentes ya lo usan solos; las animaciones propias leen estos, con los mismos valores.
    fun <T> efectos(): SpringSpec<T> = spring(1f, 1600f)
    fun <T> efectosLento(): SpringSpec<T> = spring(1f, 800f)
}

private fun esquema(p: Paleta): ColorScheme {
    val tonal = p.translucido.compositeOver(p.superficie)
    return darkColorScheme().copy(
        primary = p.elegido,
        onPrimary = p.sobreElegido,
        primaryContainer = tonal,
        onPrimaryContainer = p.texto,
        secondary = p.texto2,
        onSecondary = p.sobreElegido,
        secondaryContainer = p.texto.copy(alpha = 0.16f).compositeOver(p.superficie),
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

/**
 * El tema de BalooTV (Cristal sobre Material 3), siempre oscuro, tenga el aparato el modo que tenga (el claro se
 * quitó): `MaterialTheme` (1.4) con colores estáticos (sin color dinámico),
 * Google Sans Flex con la escala de M3 y los radios de la casa; el movimiento, el estándar de M3 (ver [Movimiento]). La onda de Material al
 * tocar, con el color del texto.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemaBalooTV(
    /** «Tamaño del texto» y «Tamaño de la descripción» de Ajustes › Catálogo. En Normal todo queda como siempre. */
    letra: TamanoLetra = TamanoLetra.NORMAL,
    descripcion: TamanoDescripcion = TamanoDescripcion.NORMAL,
    content: @Composable () -> Unit,
) {
    val paleta = PaletaOscura
    val sistema = LocalDensity.current.fontScale
    val tipografia = Tipografia.escalada(EscalaLetra.factor(letra, sistema))
    // La descripción parte de su letra de siempre y nunca queda por debajo del texto.
    val estiloDescripcion = Tipografia.conLetra(
        Tipografia.escala.bodyLarge, EscalaLetra.factor(TamanoDescripcion.pintada(descripcion, letra), sistema),
    )
    CompositionLocalProvider(
        LocalPaleta provides paleta, LocalDiseno provides disenoActual(), LocalEstiloDescripcion provides estiloDescripcion,
    ) {
        MaterialTheme(
            colorScheme = esquema(paleta),
            typography = tipografia,
            shapes = Formas.material,
        ) {
            CompositionLocalProvider(
                LocalTextStyle provides tipografia.bodyLarge,
                LocalRippleConfiguration provides RippleConfiguration(color = paleta.texto),
                content = content,
            )
        }
    }
}

/** La letra de la descripción de la ficha, con su propio ajuste. */
val LocalEstiloDescripcion = staticCompositionLocalOf { Tipografia.escala.bodyLarge }

/**
 * Dentro de una pantalla que crece con «Tamaño del texto», lo que no lo sigue: las cabeceras de alto fijo y la barra de
 * abajo. Los carteles leen [Tipografia.escala] directamente.
 */
@Composable
fun SinEscalaDeLetra(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = MaterialTheme.colorScheme, typography = Tipografia.escala, shapes = MaterialTheme.shapes) {
        CompositionLocalProvider(LocalTextStyle provides Tipografia.escala.bodyLarge, content = content)
    }
}
