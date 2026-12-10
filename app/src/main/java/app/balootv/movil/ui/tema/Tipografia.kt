package app.balootv.movil.ui.tema

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import app.balootv.movil.R

/**
 * La letra de la casa (Cristal §4): Google Sans Flex (OFL), solo en los pesos 300–700, con espaciado 0 en todos los
 * roles y la escala de Material 3 con sus nombres. Títulos en 700 y secciones en 600.
 */
object Tipografia {
    val familia = FontFamily(
        Font(R.font.google_sans_flex_300, FontWeight.Light),
        Font(R.font.google_sans_flex_400, FontWeight.Normal),
        Font(R.font.google_sans_flex_500, FontWeight.Medium),
        Font(R.font.google_sans_flex_600, FontWeight.SemiBold),
        Font(R.font.google_sans_flex_700, FontWeight.Bold),
    )

    private fun estilo(tamano: Int, linea: Int, peso: FontWeight) = TextStyle(
        fontFamily = familia,
        fontWeight = peso,
        fontSize = tamano.sp,
        lineHeight = linea.sp,
        letterSpacing = 0.sp,
    )

    /** La tabla de Cristal §4, rol a rol. */
    val escala = Typography(
        displayLarge = estilo(57, 64, FontWeight.Light),
        displayMedium = estilo(45, 52, FontWeight.Normal),
        displaySmall = estilo(36, 44, FontWeight.Normal),
        headlineLarge = estilo(32, 40, FontWeight.Bold),
        headlineMedium = estilo(28, 36, FontWeight.Bold),
        headlineSmall = estilo(24, 32, FontWeight.Medium),
        titleLarge = estilo(22, 28, FontWeight.Medium),
        titleMedium = estilo(16, 24, FontWeight.SemiBold),
        titleSmall = estilo(14, 20, FontWeight.Medium),
        bodyLarge = estilo(16, 24, FontWeight.Normal),
        bodyMedium = estilo(14, 20, FontWeight.Normal),
        bodySmall = estilo(12, 16, FontWeight.Normal),
        labelLarge = estilo(14, 20, FontWeight.Medium),
        labelMedium = estilo(12, 16, FontWeight.Medium),
        labelSmall = estilo(11, 16, FontWeight.Medium),
    )
}

/** `Text` de Material 3 con el estilo de un rol de la escala ([estilo]; por defecto, el cuerpo). Sin peso, el del rol. */
@Composable
fun Texto(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Colores.Texto,
    fontWeight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    textAlign: TextAlign? = null,
    estilo: TextStyle = MaterialTheme.typography.bodyLarge,
) {
    androidx.compose.material3.Text(
        text = text,
        modifier = modifier,
        color = color,
        fontWeight = fontWeight,
        textAlign = textAlign,
        overflow = overflow,
        maxLines = maxLines,
        style = estilo,
    )
}
