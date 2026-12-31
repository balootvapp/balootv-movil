package app.balootv.movil.ui.componentes

import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.carteles.ANCHO_SEGUIR_DP
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Tipografia
import app.balootv.movil.ui.tema.Texto

/** Velo de abajo de las tarjetas 16:9: deja leer el título blanco sobre cualquier fotograma. */
internal val SobreImagen = Color.White.copy(alpha = 0.95f)
internal val SobreImagen2 = Color.White.copy(alpha = 0.78f)

/**
 * El alto de la tarjeta en Normal (280 dp de ancho a 16:9) y el margen de abajo del texto: el test de contraste los usa.
 * Con «Tamaño de los carteles» crece; solo en una pantalla más estrecha que la tarjeta encoge.
 */
internal const val ALTO_TARJETA_EN_CURSO_DP = ANCHO_SEGUIR_DP * 9f / 16f
internal const val MARGEN_TEXTO_TARJETA_DP = 16f

/**
 * Las paradas del velo (de arriba abajo, alfa de negro): oscuro bastante arriba para que el título llegue a 4,5:1
 * sobre un fotograma blanco también con la letra al 200 % (`ContrasteTest`).
 */
private val PARADAS_VELO = listOf(
    0.15f to 0f, 0.25f to 0.22f, 0.32f to 0.45f, 0.38f to 0.58f, 0.65f to 0.66f, 1f to 0.8f,
)

/** El alfa del velo a la altura [f] (0 arriba, 1 abajo), como lo pinta el degradado. */
internal fun veloTarjetaEn(f: Float): Float {
    if (f <= PARADAS_VELO.first().first) return PARADAS_VELO.first().second
    PARADAS_VELO.zipWithNext().forEach { (a, b) ->
        if (f <= b.first) return a.second + (b.second - a.second) * (f - a.first) / (b.first - a.first)
    }
    return PARADAS_VELO.last().second
}

private val VeloInferior = Brush.verticalGradient(*PARADAS_VELO.map { (f, a) -> f to Color.Black.copy(alpha = a) }.toTypedArray())

/**
 * Tarjeta de «Seguir viendo»: fotograma 16:9 con el título, el punto corto («T2 · E4 · 48 min»; vacío, sin línea) y la
 * barra de progreso de 3 dp; [progreso] va de 0 a 1. El siguiente episodio ([siguiente]) no lleva barra vacía sino el
 * icono de siguiente delante. [descripcion] es la frase entera de C7 o C8, para TalkBack. Sin [onClick] no reacciona
 * a nada; con [onLongClick], la pulsación larga abre «Más acciones».
 */
@Composable
fun TarjetaEnCurso(
    url: String?,
    titulo: String,
    detalle: String,
    progreso: Float?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** El de `anchoSeguirViendo`: crece con «Tamaño de los carteles». */
    ancho: Dp = ANCHO_SEGUIR_DP.dp,
    onLongClick: (() -> Unit)? = null,
    siguiente: Boolean = false,
    descripcion: String? = null,
) {
    val forma = RoundedCornerShape(Formas.Pequeno)
    Box(
        modifier
            .width(ancho)
            .aspectRatio(16f / 9f) // ALTO_TARJETA_EN_CURSO_DP
            .clip(forma)
            .background(Colores.Superficie)
            .then(
                if (onClick != null) {
                    Modifier.combinedClickable(
                        onClickLabel = Frases.navegacion.abrirLaFicha,
                        onLongClickLabel = if (onLongClick != null) Frases.navegacion.masAcciones else null,
                        role = Role.Button,
                        onClick = onClick,
                        onLongClick = onLongClick,
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        if (url != null) Imagen(url, null, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(VeloInferior))
        Column(
            Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = MARGEN_TEXTO_TARJETA_DP.dp)
                .then(if (descripcion != null) Modifier.clearAndSetSemantics { contentDescription = "$titulo, $descripcion" } else Modifier),
        ) {
            Texto(titulo, color = SobreImagen, estilo = Tipografia.escala.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (detalle.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (siguiente) Icono(Iconos.Siguiente, null, color = SobreImagen2, tamano = 14.dp)
                    Texto(detalle, color = SobreImagen2, estilo = Tipografia.escala.bodySmall, maxLines = 1)
                }
            }
        }
        if (progreso != null) {
            Box(
                Modifier.align(Alignment.BottomStart).padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().height(3.dp)
                    .clip(Formas.Pildora).background(Color.White.copy(alpha = 0.25f)),
            ) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(progreso.coerceIn(0f, 1f)).background(SobreImagen))
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10)
@Composable
private fun VistaTarjetaEnCurso() = TemaBalooTV {
    TarjetaEnCurso(null, "Planta cuarta", "T2 · E4 · 48 min", 0.62f, onClick = {}, modifier = Modifier.padding(16.dp))
}
