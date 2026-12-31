package app.balootv.movil.ui.componentes

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.ui.tema.Formas
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.runtime.remember
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.LetraCompartida
import app.balootv.movil.ui.tema.LetraQueCabe
import app.balootv.movil.ui.tema.LocalPaleta
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Texto
import app.balootv.movil.ui.tema.TextoSinPartir

/**
 * La acción principal en píldora (Cristal §5): blanca, el `Button` de Material 3 tal cual,
 * en píldora fija. El [pie] es una segunda línea pequeña dentro del botón; el [icono], delante de la palabra.
 * Pendiente: el cambio de forma al pulsar llega con Material 3 1.5 (`shapes` de `ButtonDefaults`); con la 1.4 no hay.
 */
@Composable
fun BotonPrincipal(
    texto: String,
    onClick: () -> Unit,
    habilitado: Boolean = true,
    pie: String? = null,
    modifier: Modifier = Modifier,
    @DrawableRes icono: Int? = null,
    pieCargando: Boolean = false,
    /** Lo que se ofrece sobre el vídeo («Siguiente episodio», «Saltar intro»): del mismo tamaño, con el fondo oscuro, como en Windows. */
    sobreVideo: Boolean = false,
) {
    Button(
        onClick = onClick,
        enabled = habilitado,
        colors = if (sobreVideo) ButtonDefaults.buttonColors(containerColor = Colores.SobreVideo, contentColor = Colores.Texto) else ButtonDefaults.buttonColors(),
        border = if (sobreVideo) BorderStroke(1.dp, Colores.Borde) else null,
        modifier = modifier.defaultMinSize(minHeight = ALTO),
        contentPadding = RELLENO,
    ) {
        ContenidoBoton(texto, pie, icono, pieCargando)
    }
}

/**
 * Lo secundario («Saltar», «Visto», «Apuntar»): el botón tonal de M3, translúcido sobre la escena. [activo] es para los
 * que se encienden y se apagan (Vista, Apuntada): encendido lleva el blanco de lo elegido, como el chip elegido y la
 * marca de vista de los carteles, sin borde; el icono relleno lo pone quien lo llama. [apagado]: se ve como si no se
 * pudiera pulsar, pero al tocarlo explica por qué (Visto y Apuntar sin cuenta).
 */
@Composable
fun BotonSecundario(
    texto: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    habilitado: Boolean = true,
    @DrawableRes icono: Int? = null,
    pie: String? = null,
    activo: Boolean = false,
    apagado: Boolean = false,
    /** Con otro botón al lado: los dos, con la misma letra si a uno no le cabe su palabra. */
    letra: LetraCompartida? = null,
    /** Con menos relleno a los lados ([RepartoDeBotones.justo]). */
    justo: Boolean = false,
) {
    val p = LocalPaleta.current
    val fondoApagado = p.translucido.copy(alpha = p.translucido.alpha * 0.5f)
    FilledTonalButton(
        onClick = onClick,
        enabled = habilitado,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = when {
                apagado -> fondoApagado
                activo -> p.elegido
                else -> p.translucido
            },
            contentColor = when {
                apagado -> p.texto3
                activo -> p.sobreElegido
                else -> p.texto
            },
            disabledContainerColor = fondoApagado,
            disabledContentColor = p.texto3,
        ),
        border = if (activo && habilitado && !apagado) null else BorderStroke(1.dp, p.borde),
        modifier = modifier.defaultMinSize(minHeight = ALTO).semantics { if (activo) selected = true },
        contentPadding = if (justo) RELLENO_JUSTO else RELLENO,
    ) {
        ContenidoBoton(texto, pie, icono, letra = letra)
    }
}

/** El alto mínimo del botón y su relleno de arriba y de abajo: quien reparte el alto de una pantalla los cuenta. */
internal val BOTON_ALTO = 48.dp
internal val BOTON_RELLENO_V = 10.dp
private val ALTO = BOTON_ALTO
private val RELLENO_H = 20.dp
private val RELLENO = PaddingValues(horizontal = RELLENO_H, vertical = BOTON_RELLENO_V)
/** Con otro botón al lado y sin sitio para los dos textos en un renglón. */
private val RELLENO_JUSTO_H = 12.dp
private val RELLENO_JUSTO = PaddingValues(horizontal = RELLENO_JUSTO_H, vertical = BOTON_RELLENO_V)
private val ICONO = 20.dp
private val HUECO_ICONO = 8.dp

/** Hasta dónde encoge la letra de un botón para no partir una palabra. */
private const val LETRA_MINIMA = 0.6f

@Composable
private fun estiloDeBoton() = MaterialTheme.typography.labelLarge.copy(fontSize = MaterialTheme.typography.bodyLarge.fontSize)

/** Si cada palabra de [textos] cabe entera en un botón con icono de este [ancho], aunque encoja. Si no, el botón necesita más sitio. */
@Composable
internal fun cabenEnBoton(textos: List<String>, ancho: Dp): Boolean {
    val estilo = estiloDeBoton()
    val medidor = rememberTextMeasurer()
    val densidad = LocalDensity.current
    return remember(textos, ancho, estilo, densidad) {
        val hueco = with(densidad) { (ancho - RELLENO_H * 2 - ICONO - HUECO_ICONO).roundToPx() }.coerceAtLeast(1)
        textos.flatMap(LetraQueCabe::palabras)
            .all { LetraQueCabe.cabe(medidor.measure(it, estilo, softWrap = false, maxLines = 1).size.width, hueco, LETRA_MINIMA) }
    }
}

/** Dos botones de un renglón con anchos distintos: la parte del primero (de 0 a 1) y si los dos van con el relleno justo. */
internal data class RepartoDeBotones(val primero: Float, val justo: Boolean)

/**
 * Cómo se reparten [ancho] (sin el hueco entre ellos) dos botones cuyos textos miden [primero] y [segundo], para que quepan en un renglón:
 * cada uno lo suyo y, lo que sobra, a medias. [adorno] es lo que ocupa un botón sin el texto y [adornoJusto], con menos relleno. Null si ni así.
 */
internal fun repartirBotones(primero: Int, segundo: Int, ancho: Int, adorno: Int, adornoJusto: Int): RepartoDeBotones? {
    for (a in listOf(adorno, adornoJusto)) {
        val sobra = ancho - primero - segundo - a * 2
        // Un poco de holgura en cada uno: medir y pintar redondean cada uno por su lado.
        if (sobra >= HOLGURA_PX * 2) return RepartoDeBotones((primero + a + sobra / 2f) / ancho, justo = a != adorno)
    }
    return null
}

private const val HOLGURA_PX = 2

/**
 * El reparto de dos botones con icono si, a medias, una frase de dos palabras se partiría («Mark watched» junto a «Save» y el botón de
 * descargar); null si a medias caben, si es una palabra sola (que encoge) o si no hay reparto que valga. [primero] y [segundo] llevan
 * los textos de todos los estados de cada uno, para que no cambien de ancho al pulsarlos. [ancho], sin el hueco entre ellos.
 */
@Composable
internal fun repartoDeBotones(primero: List<String>, segundo: List<String>, ancho: Dp): RepartoDeBotones? {
    val estilo = estiloDeBoton()
    val medidor = rememberTextMeasurer()
    val densidad = LocalDensity.current
    return remember(primero, segundo, ancho, estilo, densidad) {
        with(densidad) {
            fun mide(texto: String) = medidor.measure(texto, estilo, softWrap = false, maxLines = 1).size.width
            val adorno = (RELLENO_H * 2 + ICONO + HUECO_ICONO).roundToPx()
            val seParte = (primero + segundo).any { ' ' in it && mide(it) + adorno > ancho.roundToPx() / 2 }
            if (!seParte) null
            else repartirBotones(primero.maxOf(::mide), segundo.maxOf(::mide), ancho.roundToPx(), adorno, (RELLENO_JUSTO_H * 2 + ICONO + HUECO_ICONO).roundToPx())
        }
    }
}

/** El alto del más alto de los botones con icono de este [ancho] y estos [textos], con la letra compartida: para que el corto no quede más bajo. */
@Composable
internal fun altoDeBotones(textos: List<String>, ancho: Dp): Dp {
    val estilo = estiloDeBoton()
    val medidor = rememberTextMeasurer()
    val densidad = LocalDensity.current
    return remember(textos, ancho, estilo, densidad) {
        with(densidad) {
            val hueco = (ancho - RELLENO_H * 2 - ICONO - HUECO_ICONO).roundToPx().coerceAtLeast(1)
            val larga = textos.flatMap(LetraQueCabe::palabras).maxOf { medidor.measure(it, estilo, softWrap = false, maxLines = 1).size.width }
            val factor = LetraQueCabe.factor(larga, hueco, LETRA_MINIMA)
            val letra = estilo.copy(fontSize = LetraQueCabe.encoger(estilo.fontSize, factor, this), lineHeight = LetraQueCabe.encoger(estilo.lineHeight, factor, this))
            val alto = textos.maxOf { medidor.measure(it, letra, maxLines = 2, constraints = Constraints(maxWidth = hueco)).size.height }
            maxOf(ALTO, alto.toDp() + BOTON_RELLENO_V * 2)
        }
    }
}

@Composable
private fun ContenidoBoton(texto: String, pie: String?, @DrawableRes icono: Int?, pieCargando: Boolean = false, letra: LetraCompartida? = null) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(HUECO_ICONO)) {
            if (icono != null) Icono(icono, null, color = LocalContentColor.current, tamano = ICONO)
            // Dos líneas como mucho: con la letra al 200 % un texto largo baja de línea en vez de cortarse. Una palabra
            // sola que no cabe («Apuntar» junto al botón de descargar, con el texto en Muy grande) encoge y no se parte.
            TextoSinPartir(
                texto, color = Color.Unspecified, estilo = estiloDeBoton(),
                maxLines = 2, textAlign = TextAlign.Center, minimo = LETRA_MINIMA, compartida = letra,
            )
        }
        if (pie != null) {
            Texto(pie, color = Color.Unspecified, estilo = MaterialTheme.typography.bodySmall, maxLines = 2, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 1.dp))
        } else if (pieCargando) {
            // El hueco de la línea que viene (Cristal §9.11): del alto de una línea de `bodySmall`, que crece con la letra.
            val alto = with(LocalDensity.current) { MaterialTheme.typography.bodySmall.lineHeight.toDp() }
            Esqueleto(
                RoundedCornerShape(Formas.Marca),
                Modifier.padding(top = 1.dp).height(alto).fillMaxWidth(0.4f).semantics { contentDescription = Frases.ficha.buscandoElEpisodio },
                color = LocalContentColor.current.copy(alpha = 0.16f),
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10)
@Composable
private fun VistaBotones() = TemaBalooTV {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BotonPrincipal(Frases.ficha.reproducir, {}, modifier = Modifier.fillMaxWidth())
        BotonPrincipal("Apuntar", {}, pie = "En Recomendadas", modifier = Modifier.fillMaxWidth())
        BotonPrincipal("Apuntar", {}, habilitado = false, modifier = Modifier.fillMaxWidth())
        BotonSecundario("Abrir la ficha", {}, Modifier.fillMaxWidth())
        BotonSecundario(Frases.navegacion.vista, {}, Modifier.fillMaxWidth(), icono = Iconos.VistoRelleno, activo = true)
    }
}
