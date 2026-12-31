package app.balootv.movil.ui.historial

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.dominio.FiltroIdeas
import app.balootv.movil.ui.componentes.ChipFiltro

/** «Todo · Películas · Series»: píldoras de cristal, blanca la elegida. */
@Composable
internal fun Filtros(filtro: FiltroIdeas, onFiltro: (FiltroIdeas) -> Unit, margen: Dp = 18.dp) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = margen, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FiltroIdeas.entries.forEach { opcion -> ChipFiltro(nombreFiltro(opcion), opcion == filtro, onClick = { onFiltro(opcion) }) }
    }
}

fun nombreFiltro(filtro: FiltroIdeas): String = when (filtro) {
    FiltroIdeas.Todo -> Frases.historial.todo
    FiltroIdeas.Peliculas -> Frases.catalogo.peliculas
    FiltroIdeas.Series -> Frases.catalogo.series
}
