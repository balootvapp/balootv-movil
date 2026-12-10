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
import app.balootv.movil.ui.tema.LocalPaleta
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Texto

/**
 * La acción principal en píldora (Cristal §5): blanca en oscuro y tinta en claro, el `Button` de Material 3 tal cual,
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

/** Lo secundario («Saltar», «Visto», «Quitar»): el botón tonal de M3, translúcido sobre la escena. */
@Composable
fun BotonSecundario(
    texto: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    habilitado: Boolean = true,
    @DrawableRes icono: Int? = null,
    pie: String? = null,
) {
    val p = LocalPaleta.current
    FilledTonalButton(
        onClick = onClick,
        enabled = habilitado,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = p.translucido,
            contentColor = p.texto,
            disabledContainerColor = p.translucido.copy(alpha = p.translucido.alpha * 0.5f),
            disabledContentColor = p.texto3,
        ),
        border = BorderStroke(1.dp, p.borde),
        modifier = modifier.defaultMinSize(minHeight = ALTO),
        contentPadding = RELLENO,
    ) {
        ContenidoBoton(texto, pie, icono)
    }
}

private val ALTO = 48.dp
private val RELLENO = PaddingValues(horizontal = 20.dp, vertical = 10.dp)

@Composable
private fun ContenidoBoton(texto: String, pie: String?, @DrawableRes icono: Int?, pieCargando: Boolean = false) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (icono != null) Icono(icono, null, color = LocalContentColor.current, tamano = 20.dp)
            // Dos líneas como mucho: con la letra al 200 % un texto largo baja de línea en vez de cortarse.
            Texto(texto, color = Color.Unspecified, estilo = MaterialTheme.typography.labelLarge.copy(fontSize = MaterialTheme.typography.bodyLarge.fontSize), maxLines = 2, textAlign = TextAlign.Center)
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
    }
}
