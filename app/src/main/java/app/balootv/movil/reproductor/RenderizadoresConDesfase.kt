package app.balootv.movil.reproductor

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.video.VideoRendererEventListener

/**
 * Los subtítulos a mano (`DesfaseSubtitulos`): el reproductor no tiene un ajuste de desfase, así que al que pinta los
 * subtítulos se le dice que el vídeo va [desfaseMs] más atrás (salen más tarde) o más adelante (salen antes). Vale
 * para todos los subtítulos, los de fuera y los que trae el vídeo, porque todos pasan por él; el audio y la imagen no
 * se tocan.
 */
@OptIn(UnstableApi::class)
class RenderizadorConDesfase(renderer: Renderer, private val desfaseMs: () -> Long) : ForwardingRenderer(renderer) {
    override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
        super.render(positionUs - desfaseMs() * 1000, elapsedRealtimeUs)
    }
}

/**
 * Los renderizadores de siempre, con los de subtítulos envueltos en [RenderizadorConDesfase] y, delante de los de
 * vídeo, el de MPEG-4 Parte 2 propio ([RenderizadorMpeg4]), que solo acepta ese formato.
 */
@OptIn(UnstableApi::class)
class RenderizadoresConDesfase(contexto: Context, private val desfaseMs: () -> Long) : DefaultRenderersFactory(contexto) {
    override fun buildTextRenderers(
        context: Context,
        output: TextOutput,
        outputLooper: Looper,
        extensionRendererMode: Int,
        out: ArrayList<Renderer>,
    ) {
        val desde = out.size
        super.buildTextRenderers(context, output, outputLooper, extensionRendererMode, out)
        for (i in desde until out.size) out[i] = RenderizadorConDesfase(out[i], desfaseMs)
    }

    override fun buildVideoRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        eventHandler: Handler,
        eventListener: VideoRendererEventListener,
        allowedVideoJoiningTimeMs: Long,
        out: ArrayList<Renderer>,
    ) {
        // Delante: el reproductor da cada pista al primero que la acepta, y el del móvil también dice que puede.
        out.add(RenderizadorMpeg4(allowedVideoJoiningTimeMs, eventHandler, eventListener, MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY))
        super.buildVideoRenderers(
            context, extensionRendererMode, mediaCodecSelector, enableDecoderFallback, eventHandler, eventListener,
            allowedVideoJoiningTimeMs, out,
        )
    }
}
