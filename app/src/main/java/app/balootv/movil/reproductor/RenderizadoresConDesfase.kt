package app.balootv.movil.reproductor

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RendererConfiguration
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.SampleStream
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener
import app.balootv.cerebro.reproduccion.ColocacionSubtitulos

/**
 * Los subtítulos a mano (`DesfaseSubtitulos`) y los corregidos (`Acompasador`): el reproductor no tiene un ajuste de desfase, así que al
 * que pinta los subtítulos se le dice que el vídeo va por donde diga la [colocacion], más atrás (salen más tarde), más adelante (salen
 * antes) o a otro ritmo. Vale para todos los subtítulos, los de fuera y los que trae el vídeo, porque todos pasan por él; el audio y la
 * imagen no se tocan.
 */
@OptIn(UnstableApi::class)
class RenderizadorConDesfase(renderer: Renderer, private val colocacion: () -> ColocacionSubtitulos) : ForwardingRenderer(renderer) {
    /** Lo que el reproductor suma a la hora del vídeo antes de dársela a quien pinta. Sin quitarlo no se puede cambiar el ritmo. */
    private var sumadoUs = 0L

    override fun enable(
        configuration: RendererConfiguration, formats: Array<Format>, stream: SampleStream, positionUs: Long, joining: Boolean,
        mayRenderStartOfStream: Boolean, startPositionUs: Long, offsetUs: Long, mediaPeriodId: MediaSource.MediaPeriodId,
    ) {
        sumadoUs = offsetUs
        super.enable(configuration, formats, stream, positionUs, joining, mayRenderStartOfStream, startPositionUs, offsetUs, mediaPeriodId)
    }

    override fun replaceStream(formats: Array<Format>, stream: SampleStream, startPositionUs: Long, offsetUs: Long, mediaPeriodId: MediaSource.MediaPeriodId) {
        sumadoUs = offsetUs
        super.replaceStream(formats, stream, startPositionUs, offsetUs, mediaPeriodId)
    }

    override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
        super.render(colocacion().enSubtitulosUs(positionUs - sumadoUs) + sumadoUs, elapsedRealtimeUs)
    }
}

/**
 * Los renderizadores de siempre, con los de subtítulos envueltos en [RenderizadorConDesfase], delante de los de
 * vídeo el de MPEG-4 Parte 2 propio ([RenderizadorMpeg4]), que solo acepta ese formato, y el de vídeo del móvil
 * cambiado por [RenderizadorVideoDv] (el mismo, con la capa base de Dolby Vision; [dv]).
 */
@OptIn(UnstableApi::class)
class RenderizadoresConDesfase(
    contexto: Context,
    private val dv: DolbyVisionEnCurso,
    private val colocacion: () -> ColocacionSubtitulos,
) : DefaultRenderersFactory(contexto) {
    override fun buildTextRenderers(
        context: Context,
        output: TextOutput,
        outputLooper: Looper,
        extensionRendererMode: Int,
        out: ArrayList<Renderer>,
    ) {
        val desde = out.size
        super.buildTextRenderers(context, output, outputLooper, extensionRendererMode, out)
        for (i in desde until out.size) out[i] = RenderizadorConDesfase(out[i], colocacion)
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
        val hechos = ArrayList<Renderer>()
        super.buildVideoRenderers(
            context, extensionRendererMode, mediaCodecSelector, enableDecoderFallback, eventHandler, eventListener,
            allowedVideoJoiningTimeMs, hechos,
        )
        // El del móvil, con los mismos ajustes que le habría puesto la fábrica.
        for (r in hechos) {
            out += if (r::class.java == MediaCodecVideoRenderer::class.java) {
                RenderizadorVideoDv(
                    MediaCodecVideoRenderer.Builder(context)
                        .setCodecAdapterFactory(codecAdapterFactory)
                        .setMediaCodecSelector(mediaCodecSelector)
                        .setAllowedJoiningTimeMs(allowedVideoJoiningTimeMs)
                        .setEnableDecoderFallback(enableDecoderFallback)
                        .setEventHandler(eventHandler)
                        .setEventListener(eventListener)
                        .setMaxDroppedFramesToNotify(MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY),
                    dv,
                )
            } else {
                r
            }
        }
    }
}
