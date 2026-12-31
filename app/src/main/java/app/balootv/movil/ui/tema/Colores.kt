package app.balootv.movil.ui.tema

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Los colores del tema, siempre oscuro (Cristal §5, `DESIGN.md`): interfaz neutra, blanco con opacidad. Texto al
 * 92 / 70 / 64 %: el terciario sube del 50 % de partida hasta llegar a 4,5:1 sobre la carátula más clara bajo el velo,
 * como pide Cristal §2.3 (`ContrasteTest`).
 */
data class Paleta(
    /** Lo que se ve donde no hay escena, y el fondo de la escena antes de que llegue la carátula. */
    val fondo: Color,
    /** Superficie opaca: hojas, diálogos, menús y huecos de lo que carga. */
    val superficie: Color,
    /** Superficie opaca un tono por encima (campos, la hoja sobre la superficie). */
    val superficieAlta: Color,
    /** Relleno translúcido de tarjetas, chips y píldoras secundarias (sin desenfoque). */
    val translucido: Color,
    /** Relleno del cristal de las barras, encima del desenfoque. */
    val cristal: Color,
    /** Borde de luz del cristal y de lo translúcido. */
    val borde: Color,
    val texto: Color,
    val texto2: Color,
    val texto3: Color,
    /** Lo que está quitado y se puede volver a poner (una fila oculta): se lee, pero se ve de un vistazo que no está. */
    val apagado: Color,
    /** La acción principal y lo elegido: blanco. */
    val elegido: Color,
    /** Lo que va encima de [elegido]. */
    val sobreElegido: Color,
    /** El velo de la escena: lo que tapa la carátula desenfocada hasta que solo queda su color. */
    val velo: Color,
)

private val Tinta = Color(0xFF141416)

val PaletaOscura = Paleta(
    fondo = Color(0xFF0E0E10),
    superficie = Color(0xFF1B1B1F),
    superficieAlta = Color(0xFF26262B),
    translucido = Color.White.copy(alpha = 0.10f),
    cristal = Color(0xFF16161A).copy(alpha = 0.62f),
    borde = Color.White.copy(alpha = 0.14f),
    texto = Color.White.copy(alpha = 0.92f),
    texto2 = Color.White.copy(alpha = 0.70f),
    // El 50 % de partida no llega a 4,5:1 sobre la carátula más clara bajo el velo (ContrasteTest): sube.
    texto3 = Color.White.copy(alpha = 0.64f),
    // En Android TV es el 40 %; aquí un poco más, que es lo que llega a 4,5:1 sobre un grupo de Ajustes (ContrasteTest).
    apagado = Color.White.copy(alpha = 0.48f),
    elegido = Color.White,
    sobreElegido = Tinta,
    velo = Color(0xFF0E0E10).copy(alpha = 0.74f),
)

val LocalPaleta = staticCompositionLocalOf { PaletaOscura }

/**
 * Los colores de la pantalla. Los dos acentos son fijos y tienen un solo
 * significado cada uno: el hocico de Baloo para «apuntado»; el amarillo, solo la nota.
 */
object Colores {
    val Fondo: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.fondo
    val Superficie: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.superficie
    val SuperficieAlta: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.superficieAlta
    val Translucido: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.translucido
    /** El fondo de lo que se toca directamente sobre el vídeo: oscuro y casi opaco, para leerse también en una escena clara. */
    val SobreVideo: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.superficie.copy(alpha = 0.94f)
    val Borde: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.borde
    val Texto: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.texto
    val Texto2: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.texto2
    val Texto3: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.texto3
    val Apagado: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.apagado

    /** La acción principal y lo elegido: blanco. */
    val Elegido: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.elegido
    val SobreElegido: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.sobreElegido

    val Acento = Color(0xFFC8762E)
    /** Solo la píldora de la nota de IMDb, como en la tele. */
    val Nota = Color(0xFFF5C518)

    /**
     * Lo que va escrito directamente sobre la imagen de un cartel (la nota de IMDb). Con un velo muy suave en esa esquina para leerse sobre carteles claros.
     */
    val SobreImagen = Color.White
    val VeloImagen = Color.Black.copy(alpha = 0.55f)

    /** Lo que va sobre el acento y sobre la nota. */
    val SobreAcento = Color(0xFF1A1206)
}
