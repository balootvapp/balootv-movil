package app.balootv.movil.reproductor

import android.os.Handler
import android.view.Surface
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.CryptoConfig
import androidx.media3.decoder.DecoderException
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.decoder.SimpleDecoder
import androidx.media3.decoder.VideoDecoderOutputBuffer
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.video.DecoderVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener

/**
 * El MPEG-4 Parte 2 (DivX, Xvid) decodificado por la app con FFmpeg (`app/nativo/mpeg4/`), para los móviles cuyo
 * decodificador no puede con él (ver [ImagenPorSoftware]). Cada imagen sale en YUV 4:2:0 y se pinta en la superficie
 * del vídeo desde el código nativo, como hace la extensión VP9 de Media3.
 */
@Suppress("UNCHECKED_CAST")
@OptIn(UnstableApi::class)
class DecodificadorMpeg4(entradas: Int, salidas: Int, tamanoEntrada: Int, extra: ByteArray?) :
    SimpleDecoder<DecoderInputBuffer, VideoDecoderOutputBuffer, DecoderException>(
        // Los rellena SimpleDecoder con createInputBuffer y createOutputBuffer.
        arrayOfNulls<DecoderInputBuffer>(entradas) as Array<DecoderInputBuffer>,
        arrayOfNulls<VideoDecoderOutputBuffer>(salidas) as Array<VideoDecoderOutputBuffer>,
    ) {

    private val contexto: Long
    private val info = IntArray(6)
    private val orden = OrdenTiemposMpeg4()

    @Volatile
    var modo: Int = C.VIDEO_OUTPUT_MODE_NONE

    init {
        contexto = if (disponible) abrirNativo(extra) else 0L
        if (contexto == 0L) {
            // SimpleDecoder ya ha arrancado su hilo: se para antes de fallar, o se quedaría esperando para siempre.
            super.release()
            throw DecoderException(
                if (disponible) "No se pudo abrir el decodificador MPEG-4." else "No se pudo cargar el decodificador MPEG-4.",
            )
        }
        setInitialInputBufferSize(tamanoEntrada)
    }

    override fun getName(): String = NOMBRE

    override fun createInputBuffer() = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_DIRECT)

    override fun createOutputBuffer() = VideoDecoderOutputBuffer { releaseOutputBuffer(it) }

    override fun createUnexpectedDecodeException(error: Throwable) = DecoderException("Fallo inesperado en MPEG-4", error)

    override fun decode(entrada: DecoderInputBuffer, salida: VideoDecoderOutputBuffer, reset: Boolean): DecoderException? {
        if (reset) {
            vaciarNativo(contexto)
            orden.vaciar()
        }
        val datos = entrada.data ?: return null
        val r = decodificarNativo(contexto, datos, datos.limit(), entrada.timeUs)
        if (r < 0) return DecoderException("El vídeo MPEG-4 no se puede decodificar ($r)")
        // La imagen que sale no es la del paquete que entra (las B van con retraso): su tiempo lo da el orden.
        orden.entra(entrada.timeUs)
        recibirNativo(contexto, info)
        if (info[0] == -1) return DecoderException("Imagen MPEG-4 en un formato que no se sabe pintar")
        val tiempo = if (info[0] == 1) orden.sale() ?: entrada.timeUs else null
        orden.recorta(info[5])
        if (tiempo == null) {
            // Aún no hay imagen: no sale nada de este paquete.
            salida.init(entrada.timeUs, modo, null)
            salida.shouldBeSkipped = true
            return null
        }
        salida.init(tiempo, modo, null)
        salida.format = entrada.format
        if (!isAtLeastOutputStartTimeUs(tiempo)) {
            salida.shouldBeSkipped = true
            return null
        }
        if (!salida.initForYuvFrame(info[1], info[2], info[3], info[4], VideoDecoderOutputBuffer.COLORSPACE_BT601)) {
            return DecoderException("No cabe la imagen MPEG-4")
        }
        if (copiarNativo(contexto, salida.data!!) != 0) return DecoderException("No se pudo copiar la imagen MPEG-4")
        return null
    }

    fun pintar(salida: VideoDecoderOutputBuffer, superficie: Surface) {
        val datos = salida.data ?: return
        if (pintarNativo(contexto, superficie, datos, salida.width, salida.height, salida.yStride, salida.uvStride) < 0) {
            throw DecoderException("No se pudo pintar la imagen MPEG-4")
        }
    }

    override fun release() {
        super.release()
        cerrarNativo(contexto)
    }

    private external fun abrirNativo(extra: ByteArray?): Long
    private external fun cerrarNativo(contexto: Long)
    private external fun vaciarNativo(contexto: Long)
    private external fun decodificarNativo(contexto: Long, datos: java.nio.ByteBuffer, largo: Int, tiempoUs: Long): Int
    private external fun recibirNativo(contexto: Long, info: IntArray)
    private external fun copiarNativo(contexto: Long, destino: java.nio.ByteBuffer): Int
    private external fun pintarNativo(
        contexto: Long, superficie: Surface, datos: java.nio.ByteBuffer, ancho: Int, alto: Int, pasoY: Int, pasoUv: Int,
    ): Int

    companion object {
        const val NOMBRE = "balootv-ffmpeg-mpeg4"

        /** Solo hay biblioteca para arm64-v8a y armeabi-v7a: en otro aparato sigue el decodificador del móvil. */
        val disponible: Boolean by lazy { runCatching { System.loadLibrary("mpeg4JNI") }.isSuccess }
    }
}

/**
 * El tamaño de la imagen que avisa el renderizador, con la proporción de píxel del vídeo. El de Media3
 * (`DecoderVideoRenderer`) la deja siempre en 1, y un MPEG-4 anamórfico (720x576 que se ve en 16:9) saldría estrujado.
 * Los demás avisos pasan uno a uno: son métodos por defecto de Java y la delegación de Kotlin (`by`) no los pasa; sin
 * el de la primera imagen, la vista del reproductor no quita su cortinilla negra.
 */
@OptIn(UnstableApi::class)
class TamanoConPixel(private val dentro: VideoRendererEventListener) : VideoRendererEventListener {
    /** La del formato de lo que se pinta; la pone el hilo del reproductor. */
    @Volatile
    var relacion: Float = 1f

    override fun onVideoSizeChanged(videoSize: VideoSize) {
        val r = relacion
        dentro.onVideoSizeChanged(
            if (r > 0f && r.isFinite() && r != videoSize.pixelWidthHeightRatio) VideoSize(videoSize.width, videoSize.height, r)
            else videoSize,
        )
    }

    override fun onVideoEnabled(counters: DecoderCounters) = dentro.onVideoEnabled(counters)

    override fun onVideoDecoderInitialized(decoderName: String, initializedTimestampMs: Long, initializationDurationMs: Long) =
        dentro.onVideoDecoderInitialized(decoderName, initializedTimestampMs, initializationDurationMs)

    override fun onVideoInputFormatChanged(format: Format, decoderReuseEvaluation: DecoderReuseEvaluation?) =
        dentro.onVideoInputFormatChanged(format, decoderReuseEvaluation)

    override fun onDroppedFrames(count: Int, elapsedMs: Long) = dentro.onDroppedFrames(count, elapsedMs)

    override fun onVideoFrameProcessingOffset(totalProcessingOffsetUs: Long, frameCount: Int) =
        dentro.onVideoFrameProcessingOffset(totalProcessingOffsetUs, frameCount)

    override fun onRenderedFirstFrame(output: Any, renderTimeMs: Long) = dentro.onRenderedFirstFrame(output, renderTimeMs)

    override fun onVideoDecoderReleased(decoderName: String) = dentro.onVideoDecoderReleased(decoderName)

    override fun onVideoDisabled(counters: DecoderCounters) = dentro.onVideoDisabled(counters)

    override fun onVideoCodecError(videoCodecError: Exception) = dentro.onVideoCodecError(videoCodecError)
}

/** El renderizador de vídeo de [DecodificadorMpeg4]: solo se ofrece para el MPEG-4 Parte 2. */
@OptIn(UnstableApi::class)
class RenderizadorMpeg4 private constructor(
    unirseMs: Long,
    manejador: Handler?,
    private val tamano: TamanoConPixel?,
    maxPerdidos: Int,
) : DecoderVideoRenderer(unirseMs, manejador, tamano, maxPerdidos) {

    constructor(unirseMs: Long, manejador: Handler?, oyente: VideoRendererEventListener?, maxPerdidos: Int) :
        this(unirseMs, manejador, oyente?.let(::TamanoConPixel), maxPerdidos)

    private var decodificador: DecodificadorMpeg4? = null

    override fun getName(): String = "RenderizadorMpeg4"

    override fun supportsFormat(format: Format): Int =
        if (ImagenPorSoftware.atiende(format.sampleMimeType) && format.cryptoType == C.CRYPTO_TYPE_NONE &&
            DecodificadorMpeg4.disponible
        ) {
            RendererCapabilities.create(
                C.FORMAT_HANDLED, RendererCapabilities.ADAPTIVE_SEAMLESS, RendererCapabilities.TUNNELING_NOT_SUPPORTED,
            )
        } else {
            RendererCapabilities.create(C.FORMAT_UNSUPPORTED_TYPE)
        }

    override fun createDecoder(format: Format, cryptoConfig: CryptoConfig?): DecodificadorMpeg4 {
        val tamano = if (format.maxInputSize != Format.NO_VALUE) format.maxInputSize else TAMANO_ENTRADA
        val extra = format.initializationData.firstOrNull()
        return DecodificadorMpeg4(ENTRADAS, SALIDAS, tamano, extra).also { decodificador = it }
    }

    override fun renderOutputBuffer(salida: VideoDecoderOutputBuffer, tiempoUs: Long, formato: Format) {
        // Antes del aviso de tamaño, que lo da el renderizador al pintar.
        tamano?.relacion = formato.pixelWidthHeightRatio
        super.renderOutputBuffer(salida, tiempoUs, formato)
    }

    override fun renderOutputBufferToSurface(salida: VideoDecoderOutputBuffer, superficie: Surface) {
        val d = decodificador ?: throw DecoderException("Decodificador MPEG-4 sin abrir")
        try {
            d.pintar(salida, superficie)
        } finally {
            salida.release()
        }
    }

    override fun setDecoderOutputMode(modo: Int) {
        decodificador?.modo = modo
    }

    override fun canReuseDecoder(nombre: String, antes: Format, ahora: Format) =
        DecoderReuseEvaluation(nombre, antes, ahora, DecoderReuseEvaluation.REUSE_RESULT_YES_WITHOUT_RECONFIGURATION, 0)

    private companion object {
        const val ENTRADAS = 4
        const val SALIDAS = 4
        const val TAMANO_ENTRADA = 768 * 1024
    }
}
