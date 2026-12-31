package app.balootv.movil.ui.componentes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Texto

/** Lo que dice la píldora de después de apuntar en la ficha. */
val AVISO_APUNTADA: String get() = Frases.miLista.apuntadaAhora

/** «Apuntada en Mi lista · Pensión Albatros», al pie de la ficha: el acento, porque es el estado «apuntado». */
@Composable
fun AvisoApuntada(titulo: String, modifier: Modifier = Modifier) {
    Row(
        modifier.padding(horizontal = 18.dp).translucido(Formas.Pildora).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icono(Iconos.Hecho, null, color = Colores.Acento, tamano = 20.dp)
        Texto(AVISO_APUNTADA, color = Colores.Acento, estilo = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
        if (titulo.isNotBlank()) {
            Texto(titulo, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
        }
    }
}

/** Lo que dice la píldora cuando la cuenta no deja apuntar el título: con SIMKL, lo ya visto o empezado. */
val AVISO_NO_APUNTADA: String get() = Frases.miLista.simklNoDeja

/**
 * La píldora de [AVISO_NO_APUNTADA], en el mismo sitio que [AvisoApuntada] y sin acento: no ha pasado nada. Son dos
 * renglones sobre el fondo de la ficha, así que lleva un velo oscuro debajo para leerse sobre una imagen clara.
 */
@Composable
fun AvisoNoApuntada(modifier: Modifier = Modifier) {
    val forma = RoundedCornerShape(Formas.Medio)
    Row(
        modifier.padding(horizontal = 18.dp).background(Color.Black.copy(alpha = 0.55f), forma).translucido(forma, conTexto = true)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Texto(AVISO_NO_APUNTADA, color = Colores.Texto, estilo = MaterialTheme.typography.bodyMedium, maxLines = 3)
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10)
@Composable
private fun VistaAvisoApuntada() = TemaBalooTV { AvisoApuntada("Pensión Albatros") }
