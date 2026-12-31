package app.balootv.movil.ui.tema

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import app.balootv.cerebro.ajustes.EscalaLetra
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

    /** Hasta el cuerpo (16) la letra crece entera con «Tamaño del texto»; desde el título grande (22), la mitad. */
    private const val TEXTOS = 16f
    private const val TITULOS = 22f

    /** [estilo] con el aumento de [factor], el interlineado en la misma proporción. Con 1 es el mismo objeto. */
    fun conLetra(estilo: TextStyle, factor: Float): TextStyle {
        if (factor == 1f) return estilo
        val nuevo = EscalaLetra.escalar(estilo.fontSize.value, factor, TEXTOS, TITULOS)
        return estilo.copy(fontSize = nuevo.sp, lineHeight = (estilo.lineHeight.value * nuevo / estilo.fontSize.value).sp)
    }

    /** La escala entera con «Tamaño del texto» en [factor]. En Normal (1) es [escala], sin tocar nada. */
    fun escalada(factor: Float): Typography = if (factor == 1f) escala else Typography(
        displayLarge = conLetra(escala.displayLarge, factor),
        displayMedium = conLetra(escala.displayMedium, factor),
        displaySmall = conLetra(escala.displaySmall, factor),
        headlineLarge = conLetra(escala.headlineLarge, factor),
        headlineMedium = conLetra(escala.headlineMedium, factor),
        headlineSmall = conLetra(escala.headlineSmall, factor),
        titleLarge = conLetra(escala.titleLarge, factor),
        titleMedium = conLetra(escala.titleMedium, factor),
        titleSmall = conLetra(escala.titleSmall, factor),
        bodyLarge = conLetra(escala.bodyLarge, factor),
        bodyMedium = conLetra(escala.bodyMedium, factor),
        bodySmall = conLetra(escala.bodySmall, factor),
        labelLarge = conLetra(escala.labelLarge, factor),
        labelMedium = conLetra(escala.labelMedium, factor),
        labelSmall = conLetra(escala.labelSmall, factor),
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

/**
 * Un [Texto] que nunca parte una palabra por dentro («Imprescindible-s», «Gladiat-or»): si la palabra más larga no cabe
 * en el ancho que hay, la letra encoge lo justo para que quepa, sin bajar de [minimo] veces el tamaño del rol.
 * Para nombres en sitios estrechos (una fila con botones, el relleno de un cartel); un párrafo no lo necesita.
 */
@Composable
fun TextoSinPartir(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Colores.Texto,
    fontWeight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
    textAlign: TextAlign? = null,
    estilo: TextStyle = MaterialTheme.typography.bodyLarge,
    /** Hasta dónde puede encoger la letra. */
    minimo: Float = LetraQueCabe.MINIMO,
    /** Con otros textos hermanos (dos botones de un renglón): todos van con la letra del que más encoge. */
    compartida: LetraCompartida? = null,
) {
    val medidor = rememberTextMeasurer()
    val conPeso = if (fontWeight != null) estilo.copy(fontWeight = fontWeight) else estilo
    BoxWithConstraints(modifier) {
        val ancho = constraints.maxWidth
        val factor = remember(text, conPeso, ancho, minimo) {
            val larga = LetraQueCabe.palabras(text).maxOfOrNull { medidor.measure(it, conPeso, softWrap = false, maxLines = 1).size.width } ?: 0
            LetraQueCabe.factor(larga, ancho, minimo)
        }.let { propio ->
            if (compartida == null) return@let propio
            val quien = remember { Any() }
            SideEffect { compartida.apuntar(quien, propio) }
            DisposableEffect(compartida) { onDispose { compartida.quitar(quien) } }
            minOf(propio, compartida.factor)
        }
        val ajustado = if (factor == 1f) conPeso
        else with(LocalDensity.current) {
            conPeso.copy(fontSize = LetraQueCabe.encoger(conPeso.fontSize, factor, this), lineHeight = LetraQueCabe.encoger(conPeso.lineHeight, factor, this))
        }
        Texto(text, color = color, maxLines = maxLines, textAlign = textAlign, estilo = ajustado)
    }
}

/**
 * La letra de varios [TextoSinPartir] que van juntos: cada uno apunta lo que encoge y todos pintan con el menor, para
 * que «Visto» y «Apuntar» no salgan uno grande y otro pequeño en el mismo renglón.
 */
@Stable
class LetraCompartida {
    private val factores = mutableStateMapOf<Any, Float>()

    val factor: Float get() = factores.values.minOrNull() ?: 1f

    fun apuntar(quien: Any, factor: Float) {
        if (factores[quien] != factor) factores[quien] = factor
    }

    fun quitar(quien: Any) {
        factores.remove(quien)
    }
}

/** Las cuentas de [TextoSinPartir], sin Compose. */
object LetraQueCabe {
    /** Por debajo de esto la letra no encoge más: se leería peor que una palabra partida. */
    const val MINIMO = 0.7f

    /** Un punto de holgura: medir y pintar redondean cada uno por su lado. */
    private const val HOLGURA = 0.98f

    /** Las palabras de [texto]: lo que va entre espacios. Un guion no parte («Spider-Man» puede saltar tras el guion). */
    fun palabras(texto: String): List<String> = texto.split(' ', '\n').flatMap { p ->
        // Tras un guion el texto sí puede saltar de renglón: cada trozo cuenta por separado, con su guion.
        p.split(Regex("(?<=-)")).filter { it.isNotEmpty() }
    }

    /** Por cuánto hay que multiplicar la letra para que una palabra de [anchoPalabra] quepa en [anchoDisponible]. */
    fun factor(anchoPalabra: Int, anchoDisponible: Int, minimo: Float = MINIMO): Float = when {
        anchoPalabra <= 0 || anchoDisponible <= 0 || anchoPalabra <= anchoDisponible -> 1f
        else -> (anchoDisponible * HOLGURA / anchoPalabra).coerceIn(minimo, 1f)
    }

    /**
     * [tamano] encogido a [factor] en la pantalla. No basta con multiplicar los `sp`: desde Android 14, con la letra del
     * sistema grande, una letra más pequeña crece más que una mayor, así que encogía menos de lo contado («Mark watch…»).
     */
    fun encoger(tamano: TextUnit, factor: Float, densidad: Density): TextUnit =
        if (tamano.isSp) with(densidad) { (tamano.toPx() * factor).toSp() } else tamano

    /** Si la palabra cabe entera sin que la letra baje de [minimo]. Si no, hay que darle más ancho. */
    fun cabe(anchoPalabra: Int, anchoDisponible: Int, minimo: Float = MINIMO): Boolean =
        anchoPalabra <= 0 || anchoDisponible <= 0 || anchoPalabra <= anchoDisponible || anchoDisponible * HOLGURA / anchoPalabra >= minimo
}
