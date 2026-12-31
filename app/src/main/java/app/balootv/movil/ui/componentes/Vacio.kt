package app.balootv.movil.ui.componentes

import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.balootv.movil.R
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Texto

/**
 * Estado vacío: Baloo (el banner de la tele) y una frase, con una acción si la hay («Vincular Trakt»). Ocupa el
 * hueco que le dejen y se centra en él. Sin [dibujo] (con el teclado abierto no hay sitio), solo la frase, arriba.
 */
@Composable
fun Vacio(texto: String, accion: String? = null, onAccion: (() -> Unit)? = null, dibujo: Boolean = true) {
    Box(
        Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = if (dibujo) 0.dp else 16.dp),
        contentAlignment = if (dibujo) Alignment.Center else Alignment.TopCenter,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (dibujo) {
                Image(
                    painterResource(R.drawable.balootv_banner), contentDescription = null,
                    modifier = Modifier.width(160.dp).clip(RoundedCornerShape(Formas.Tarjeta)),
                )
            }
            Texto(texto, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            if (accion != null && onAccion != null) {
                BotonPrincipal(accion, onAccion)
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, heightDp = 480)
@Composable
private fun VistaVacio() = TemaBalooTV {
    Vacio("Aún no has apuntado nada. Busca un título y apúntalo")
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, heightDp = 480)
@Composable
private fun VistaVacioConAccion() = TemaBalooTV {
    Vacio("Vincula Trakt para ver lo que tienes a medias", "Vincular Trakt", onAccion = {})
}
