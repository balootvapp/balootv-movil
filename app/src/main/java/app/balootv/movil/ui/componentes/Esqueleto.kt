package app.balootv.movil.ui.componentes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.TemaBalooTV

/**
 * Hueco de lo que está cargando, del mismo tamaño y forma que lo que viene: el [modifier] le da las medidas. Quieto,
 * sin destellos: lo que llega lo sustituye con el fundido de la imagen. Dentro de un botón, [color] es el de su
 * contenido, rebajado.
 */
@Composable
fun Esqueleto(forma: Shape, modifier: Modifier = Modifier, color: Color = Colores.Superficie) {
    Box(modifier.background(color, forma))
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10)
@Composable
private fun VistaEsqueleto() = TemaBalooTV {
    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Esqueleto(RoundedCornerShape(Formas.Pequeno), Modifier.width(214.dp).aspectRatio(16f / 9f))
        Esqueleto(RoundedCornerShape(Formas.Pequeno), Modifier.width(78.dp).aspectRatio(2f / 3f))
    }
}
