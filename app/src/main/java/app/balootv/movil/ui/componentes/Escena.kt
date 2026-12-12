package app.balootv.movil.ui.componentes

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import app.balootv.movil.ui.tema.Movimiento
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.transformations
import coil3.size.Size
import coil3.transform.Transformation
import app.balootv.movil.ui.tema.LocalPaleta

/**
 * La escena de la pantalla (`DESIGN.md`): la carátula del título que manda, desenfocada una vez (se baja a 40 px de
 * ancho y se difumina al cargarla, no en cada fotograma) y velada hasta que solo queda su color. Quieta: cambia con un
 * fundido cuando cambia [imagen]. Sin imagen, un degradado oscuro neutro (o claro, en el tema claro).
 *
 * El contenido va encima; nada de la escena se mueve debajo del cristal de las barras.
 */
@Composable
fun Escena(imagen: String?, modifier: Modifier = Modifier, contenido: @Composable BoxScope.() -> Unit = {}) {
    val p = LocalPaleta.current
    Box(modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize().fuenteCristal(capa = 0f).background(p.fondo)) {
        Crossfade(imagen, animationSpec = Movimiento.efectosLento(), label = "escena") { url ->
            if (url != null) {
                val contexto = LocalContext.current
                val peticion = remember(url) {
                    ImageRequest.Builder(contexto).data(url).size(Size(ANCHO_ESCENA, ANCHO_ESCENA * 3 / 2))
                        .transformations(Difuminado).build()
                }
                AsyncImage(
                    peticion, contentDescription = null, contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.High, modifier = Modifier.fillMaxSize(),
                )
            }
        }
        // El velo: arriba deja ver algo del color; abajo se funde con el fondo para que las filas se lean.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to p.velo,
                    0.55f to p.velo.copy(alpha = (p.velo.alpha + 0.12f).coerceAtMost(1f)),
                    1f to p.fondo,
                ),
            ),
        )
    }
        contenido()
    }
}

private const val ANCHO_ESCENA = 40

/** Difumina la carátula ya reducida: tres pasadas de caja, que dejan solo el color. */
private object Difuminado : Transformation() {
    override val cacheKey: String = "escena-difuminada-3x3"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width
        val h = input.height
        val px = IntArray(w * h)
        input.getPixels(px, 0, w, 0, 0, w, h)
        repeat(3) { difuminarCaja(px, w, h, radio = 3) }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }
}

/** Difuminado de caja separable sobre [px] (ARGB), en el sitio. Lógica pura: se prueba sin Android. */
internal fun difuminarCaja(px: IntArray, w: Int, h: Int, radio: Int) {
    val tmp = IntArray(px.size)
    pasada(px, tmp, w, h, radio, horizontal = true)
    pasada(tmp, px, w, h, radio, horizontal = false)
}

private fun pasada(origen: IntArray, destino: IntArray, w: Int, h: Int, radio: Int, horizontal: Boolean) {
    val largo = if (horizontal) w else h
    val lineas = if (horizontal) h else w
    for (l in 0 until lineas) {
        for (i in 0 until largo) {
            var a = 0; var r = 0; var g = 0; var b = 0; var n = 0
            for (k in -radio..radio) {
                val j = (i + k).coerceIn(0, largo - 1)
                val c = if (horizontal) origen[l * w + j] else origen[j * w + l]
                a += c ushr 24 and 0xFF; r += c shr 16 and 0xFF; g += c shr 8 and 0xFF; b += c and 0xFF
                n++
            }
            val v = (a / n shl 24) or (r / n shl 16) or (g / n shl 8) or (b / n)
            if (horizontal) destino[l * w + i] = v else destino[i * w + l] = v
        }
    }
}
