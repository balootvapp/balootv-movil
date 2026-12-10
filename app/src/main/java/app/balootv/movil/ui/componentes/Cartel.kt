package app.balootv.movil.ui.componentes

import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.Movimiento
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Texto

/**
 * Cartel 2:3 de TMDB con el logo de la plataforma en la esquina, como en la tele. Sin imagen, el título sobre la
 * superficie. El [pie] va debajo en gris. [sinSubir] pone un punto discreto arriba a la izquierda:
 * aún espera en la cola de Trakt. [vista] pone el círculo blanco con ✓ arriba a la derecha, como en la saga de la tele
 * (va donde el logo: la saga no lleva). Sin [onClick] no reacciona a nada.
 *
 * TalkBack lee el cartel entero como [descripcion] («Pensión Albatros, 2025»), con [accion] («Abrir la ficha»)
 * y, si hay [onLongClick], «Más acciones»; con [descripcion] null es decorativo (va dentro de una fila que ya dice el título).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Cartel(
    url: String?,
    titulo: String,
    logoPlataforma: String?,
    pie: String?,
    ancho: Dp = 78.dp,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    descripcion: String? = titulo,
    sinSubir: Boolean = false,
    accion: String = "Abrir la ficha",
    vista: Boolean = false,
) {
    val forma = RoundedCornerShape(Formas.Pequeno)
    Column(modifier.width(ancho), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(forma)
                .background(Colores.Superficie)
                .then(if (descripcion != null) Modifier.semantics(mergeDescendants = true) { contentDescription = descripcion } else Modifier)
                .then(
                    if (onClick != null) {
                        Modifier.combinedClickable(
                            onClickLabel = accion,
                            onLongClickLabel = if (onLongClick != null) "Más acciones" else null,
                            role = Role.Button,
                            onClick = onClick,
                            onLongClick = onLongClick,
                        )
                    } else {
                        Modifier
                    },
                ),
        ) {
            // El título debajo de la imagen: se ve mientras llega y si no llega (sin red y sin caché). Lo de dentro no se
            // lee suelto: lo dice [descripcion].
            Texto(
                titulo, estilo = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 3,
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).clearAndSetSemantics {},
            )
            if (url != null) Imagen(url, null, Modifier.fillMaxWidth().aspectRatio(2f / 3f), conFondo = false)
            if (sinSubir) {
                Box(
                    Modifier.align(Alignment.TopStart).padding(6.dp).size(18.dp).clip(Formas.Pildora).background(Colores.SuperficieAlta),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(6.dp).background(Colores.Texto2, Formas.Pildora))
                }
            }
            if (logoPlataforma != null) {
                // En los carteles pequeños (resultados de Buscar) el logo encoge para no tapar media imagen.
                val pequeno = ancho < 64.dp
                Imagen(
                    logoPlataforma, null,
                    Modifier.align(Alignment.TopEnd).padding(if (pequeno) 4.dp else 6.dp).size(if (pequeno) 16.dp else 20.dp)
                        .clip(RoundedCornerShape(Formas.Marca)),
                )
            }
            if (vista) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp).background(Colores.Elegido, Formas.Pildora),
                    contentAlignment = Alignment.Center,
                ) {
                    Icono(Iconos.Hecho, null, color = Colores.SobreElegido, tamano = 15.dp)
                }
            }
        }
        if (pie != null) {
            Texto(pie, color = Colores.Texto2, estilo = MaterialTheme.typography.bodySmall, maxLines = 2, modifier = Modifier.clearAndSetSemantics {})
        }
    }
}

/** Imagen de red con el fundido de 200 ms y, con [conFondo], la superficie mientras llega o si no llega. */
@Composable
internal fun Imagen(url: String, descripcion: String?, modifier: Modifier = Modifier, conFondo: Boolean = true) {
    val contexto = LocalContext.current
    val peticion = remember(url) { ImageRequest.Builder(contexto).data(url).crossfade(Movimiento.CORTO).build() }
    AsyncImage(
        model = peticion,
        contentDescription = descripcion,
        placeholder = if (conFondo) ColorPainter(Colores.Superficie) else null,
        error = if (conFondo) ColorPainter(Colores.Superficie) else null,
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10)
@Composable
private fun VistaCartel() = TemaBalooTV {
    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Cartel(null, "Faro de invierno", null, null, onClick = {})
        Cartel(null, "Pensión Albatros", null, "2025", sinSubir = true)
        Cartel(null, "El cartógrafo", null, "2023", vista = true)
    }
}
