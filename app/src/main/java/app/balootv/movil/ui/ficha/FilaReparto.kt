package app.balootv.movil.ui.ficha

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.dominio.PapelFicha
import app.balootv.movil.dominio.PersonaFicha
import app.balootv.movil.ui.Ruta
import app.balootv.movil.ui.componentes.Imagen
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Texto

/**
 * «Dirección y reparto»: la última fila de la ficha, con un círculo con foto y
 * el nombre debajo; la segunda línea dice «Dirección», «Creación» o el personaje. Las fotos se piden
 * solo cuando la fila entra en pantalla, no al abrir la ficha. La fila va de borde a borde ([ancho]) como la saga.
 */
@Composable
internal fun FilaReparto(personas: List<PersonaFicha>, ancho: Dp, onPersona: (Ruta.Persona) -> Unit) {
    var aLaVista by remember { mutableStateOf(false) }
    Column(
        Modifier.padding(top = 12.dp).onGloballyPositioned { if (!aLaVista && it.boundsInWindow().height > 0f) aLaVista = true },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Texto(Frases.ficha.direccionYReparto, estilo = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        LazyRow(
            Modifier.requiredWidth(ancho),
            contentPadding = PaddingValues(horizontal = Lado),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(personas, key = { "${it.papel}:${it.id}" }) { p ->
                CirculoPersona(p, conFoto = aLaVista) { onPersona(Ruta.Persona(p.id, p.nombre, p.papel.name)) }
            }
        }
    }
}

@Composable
private fun CirculoPersona(p: PersonaFicha, conFoto: Boolean, onClick: () -> Unit) {
    val dicho = listOfNotNull(p.nombre, p.segundaLinea).joinToString(", ")
    Column(
        Modifier.width(AnchoPersona).clip(RoundedCornerShape(Formas.Pequeno))
            .clickable(role = Role.Button, onClickLabel = Frases.ficha.verSusTitulos, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = dicho }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(Circulo).clip(CircleShape).background(Colores.SuperficieAlta), contentAlignment = Alignment.Center) {
            if (p.foto != null) {
                if (conFoto) Imagen(p.foto, null, Modifier.size(Circulo))
            } else {
                Texto(p.iniciales, color = Colores.Texto2, estilo = MaterialTheme.typography.titleMedium, modifier = Modifier.clearAndSetSemantics {})
            }
        }
        // El hueco de dos líneas de nombre y una debajo, para que la fila no cambie de alto al pasarla.
        val letra = MaterialTheme.typography
        val alto = with(LocalDensity.current) { (letra.bodySmall.lineHeight * 2).toDp() + letra.labelSmall.lineHeight.toDp() }
        Column(Modifier.heightIn(min = alto).clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) {
            Texto(
                p.nombre, estilo = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            p.segundaLinea?.let {
                Texto(
                    it, color = Colores.Texto2, estilo = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

private val Lado = 18.dp
private val Circulo = 72.dp
private val AnchoPersona = 84.dp

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10)
@Composable
private fun VistaFilaReparto() = TemaBalooTV {
    Row(Modifier.padding(vertical = 16.dp)) {
        FilaReparto(
            listOf(
                PersonaFicha(1, "Lucía Ferrer", null, PapelFicha.DIRECCION, "LF"),
                PersonaFicha(2, "Marcos de la Peña Villalobos", null, PapelFicha.REPARTO, "MV", "Comandante Villalobos"),
                PersonaFicha(3, "Ana Ruiz", null, PapelFicha.REPARTO, "AR"),
            ),
            400.dp, {},
        )
    }
}
