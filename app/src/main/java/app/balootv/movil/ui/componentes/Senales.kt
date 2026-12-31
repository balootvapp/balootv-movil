package app.balootv.movil.ui.componentes

import androidx.compose.material3.MaterialTheme
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.ui.AVISO_MS
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Texto
import kotlinx.coroutines.delay

/*
 * Las señales cortas: la píldora de la nota, la barrita
 * de lo que queda y el icono que dice su texto al mantenerlo pulsado. Las mismas que en la tele.
 */

/** La píldora amarilla de la nota de IMDb, como en la tele: el único amarillo de la app. */
@Composable
fun PildoraNota(texto: String, modifier: Modifier = Modifier) {
    Texto(
        texto, color = Colores.SobreAcento, estilo = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = modifier.clip(RoundedCornerShape(Formas.Marca)).background(Colores.Nota).padding(horizontal = 5.dp),
    )
}

/** La barra de lo que va visto (de 0 a 1), la de las tarjetas de Seguir viendo en pequeño. */
@Composable
fun Barrita(progreso: Float, modifier: Modifier = Modifier, ancho: Dp = 26.dp) {
    Box(modifier.width(ancho).height(3.dp).clip(Formas.Pildora).background(Colores.Texto3.copy(alpha = 0.35f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progreso.coerceIn(0f, 1f)).background(Colores.Elegido))
    }
}

/**
 * Un icono que va solo (un sí o un no, como la escena de los créditos): TalkBack lee [texto] y, al mantenerlo pulsado,
 * sale encima en cristal durante 2,5 s.
 */
@Composable
fun IconoConTexto(@DrawableRes id: Int, texto: String, modifier: Modifier = Modifier, tamano: Dp = 16.dp, color: Color = Colores.Texto2) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (visible) {
            delay(AVISO_MS)
            visible = false
        }
    }
    Box(
        modifier.semantics { contentDescription = texto }
            .pointerInput(texto) { detectTapGestures(onLongPress = { visible = true }) },
    ) {
        Icono(id, null, color = color, tamano = tamano)
        if (visible) {
            val encima = with(LocalDensity.current) { -(tamano + 36.dp).roundToPx() }
            Popup(alignment = Alignment.TopStart, offset = IntOffset(0, encima), onDismissRequest = { visible = false }) {
                Texto(
                    texto, estilo = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(Formas.Marca)).background(Colores.SuperficieAlta).padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10)
@Composable
private fun VistaSenales() = TemaBalooTV {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PildoraNota("IMDb 8,0")
            Texto("2026 · Acción, aventura", color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
            IconoConTexto(Iconos.Escena, Frases.ficha.escenaPoscreditos)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Barrita(0.4f)
            Texto("24 min", color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
        }
    }
}
