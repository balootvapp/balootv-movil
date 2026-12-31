package app.balootv.movil.ui.componentes

import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.TemaBalooTV

/**
 * El chip de filtro de Material 3 con el aspecto de la casa: translúcido con borde de luz en reposo y, elegido, el color
 * de lo elegido (blanco). Sin desenfoque: va sobre la escena.
 */
@Composable
fun ChipFiltro(texto: String, elegido: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FilterChip(
        selected = elegido,
        onClick = onClick,
        label = { Text(texto, maxLines = 1) },
        modifier = modifier,
        shape = Formas.Pildora,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Colores.Translucido,
            labelColor = Colores.Texto,
            selectedContainerColor = Colores.Elegido,
            selectedLabelColor = Colores.SobreElegido,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = elegido,
            borderColor = Colores.Borde,
            selectedBorderColor = Color.Transparent,
        ),
    )
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10)
@Composable
private fun VistaChips() = TemaBalooTV {
    androidx.compose.foundation.layout.Row {
        ChipFiltro(Frases.catalogo.peliculas, elegido = true, onClick = {})
        ChipFiltro(Frases.catalogo.series, elegido = false, onClick = {})
    }
}
