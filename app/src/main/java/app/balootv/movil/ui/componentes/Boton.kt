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
import androidx.compose.ui.unit.dp
import app.balootv.movil.ui.tema.LetraCompartida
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
) {
    Button(
        onClick = onClick,
        enabled = habilitado,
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
        contentPadding = RELLENO,
    ) {
        ContenidoBoton(texto, pie, icono, letra = letra)
    }
}

/** El alto mínimo del botón y su relleno de arriba y de abajo: quien reparte el alto de una pantalla los cuenta. */
internal val BOTON_ALTO = 48.dp
internal val BOTON_RELLENO_V = 10.dp
private val ALTO = BOTON_ALTO
private val RELLENO = PaddingValues(horizontal = 20.dp, vertical = BOTON_RELLENO_V)

@Composable
private fun ContenidoBoton(texto: String, pie: String?, @DrawableRes icono: Int?, pieCargando: Boolean = false, letra: LetraCompartida? = null) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (icono != null) Icono(icono, null, color = LocalContentColor.current, tamano = 20.dp)
            // Dos líneas como mucho: con la letra al 200 % un texto largo baja de línea en vez de cortarse. Una palabra
            // sola que no cabe («Apuntar» junto al botón de descargar, con el texto en Muy grande) encoge y no se parte.
            TextoSinPartir(
                texto, color = Color.Unspecified, estilo = MaterialTheme.typography.labelLarge.copy(fontSize = MaterialTheme.typography.bodyLarge.fontSize),
                maxLines = 2, textAlign = TextAlign.Center, minimo = 0.6f, compartida = letra,
            )
        }
        if (pie != null) {
            Texto(pie, color = Color.Unspecified, estilo = MaterialTheme.typography.bodySmall, maxLines = 2, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 1.dp))
        } else if (pieCargando) {
            // El hueco de la línea que viene (Cristal §9.11): del alto de una línea de `bodySmall`, que crece con la letra.
            val alto = with(LocalDensity.current) { MaterialTheme.typography.bodySmall.lineHeight.toDp() }
            Esqueleto(
                RoundedCornerShape(Formas.Marca),
                Modifier.padding(top = 1.dp).height(alto).fillMaxWidth(0.4f).semantics { contentDescription = "Buscando el episodio" },
                color = LocalContentColor.current.copy(alpha = 0.16f),
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10)
@Composable
private fun VistaBotones() = TemaBalooTV {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BotonPrincipal("Reproducir", {}, modifier = Modifier.fillMaxWidth())
        BotonPrincipal("Apuntar", {}, pie = "En Recomendadas", modifier = Modifier.fillMaxWidth())
        BotonPrincipal("Apuntar", {}, habilitado = false, modifier = Modifier.fillMaxWidth())
        BotonSecundario("Abrir la ficha", {}, Modifier.fillMaxWidth())
        BotonSecundario("Vista", {}, Modifier.fillMaxWidth(), icono = Iconos.VistoRelleno, activo = true)
    }
}
