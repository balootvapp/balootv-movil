package app.balootv.movil.ui.componentes

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import app.balootv.cerebro.imagen.Difuminado
import coil3.request.ImageRequest
import coil3.request.transformations
import coil3.size.Size
import coil3.transform.Transformation
import java.nio.ByteBuffer

/** Ajustes › Configuración avanzada › «Difuminar los episodios sin ver» (encendido de fábrica). */
val LocalDifuminarSinVer = compositionLocalOf { true }

/**
 * La imagen de un episodio que aún no se ha visto ni empezado, difuminada para que no destripe nada (como la tele y
 * Windows). Se difumina al decodificarla, fuera del hilo de la interfaz y una sola vez: Coil guarda la ya difuminada.
 * Visto o empezado, o con el ajuste apagado, [url] tal cual.
 */
@Composable
fun imagenSinVer(url: String?, sinVer: Boolean): Any? {
    val contexto = LocalContext.current
    val difuminar = sinVer && LocalDifuminarSinVer.current
    return remember(url, difuminar) {
        if (url == null || !difuminar) url else ImageRequest.Builder(contexto).data(url).transformations(Antispoiler).build()
    }
}

/** El difuminado común ([Difuminado]) sobre los píxeles de la imagen ya reducida a su tamaño en pantalla. */
private object Antispoiler : Transformation() {
    override val cacheKey: String = "sin-ver-3x"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        // Una copia en memoria normal: los mapas de bits de la gráfica no dejan leer sus píxeles.
        val copia = input.copy(Bitmap.Config.ARGB_8888, true) ?: return input
        val w = copia.width
        val h = copia.height
        if (w <= 0 || h <= 0) return input
        val px = ByteBuffer.allocate(w * h * 4)
        copia.copyPixelsToBuffer(px)
        Difuminado.difuminar(px.array(), w, h, Difuminado.radio(w))
        px.rewind()
        copia.copyPixelsFromBuffer(px)
        return copia
    }
}
