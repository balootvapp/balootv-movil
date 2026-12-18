package app.balootv.movil.reproductor

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.avi.AviExtractor
import androidx.media3.extractor.text.SubtitleParser

/**
 * Los extractores de siempre, con el de AVI envuelto para que el sonido vaya a su tiempo ([TiemposAudioAvi]): el
 * extractor lee las cabeceras (`hdrl`) y el índice (`idx1`) y aquí se copian al pasar; luego, cada trozo de audio
 * sale con el tiempo que le darían FFmpeg y mpv. Lo demás (vídeo, otros contenedores) pasa sin tocar.
 */
@OptIn(UnstableApi::class)
class ExtractoresAvi(private val base: ExtractorsFactory = DefaultExtractorsFactory()) : ExtractorsFactory {

    override fun createExtractors(): Array<Extractor> = base.createExtractors().map(::envolver).toTypedArray()

    override fun createExtractors(uri: Uri, responseHeaders: Map<String, List<String>>): Array<Extractor> =
        base.createExtractors(uri, responseHeaders).map(::envolver).toTypedArray()

    // DefaultMediaSourceFactory configura los subtítulos de dentro del vídeo por aquí: se pasa a los de siempre.
    @Deprecated("Como en ExtractorsFactory")
    @Suppress("DEPRECATION")
    override fun experimentalSetTextTrackTranscodingEnabled(enabled: Boolean): ExtractorsFactory =
        apply { base.experimentalSetTextTrackTranscodingEnabled(enabled) }

    override fun setSubtitleParserFactory(factory: SubtitleParser.Factory): ExtractorsFactory =
        apply { base.setSubtitleParserFactory(factory) }

    override fun experimentalSetCodecsToParseWithinGopSampleDependencies(codecFlags: Int): ExtractorsFactory =
        apply { base.experimentalSetCodecsToParseWithinGopSampleDependencies(codecFlags) }

    private fun envolver(e: Extractor): Extractor = if (e.underlyingImplementation is AviExtractor) AviConSonidoATiempo(e) else e
}

@OptIn(UnstableApi::class)
private class AviConSonidoATiempo(private val e: Extractor) : Extractor by e {
    private var hdrl: ByteArray? = null
    private var tiempos: TiemposAudioAvi? = null
    /** Los últimos 8 bytes leídos con readFully: la cabecera del trozo que viene después. */
    private var cabecera: ByteArray? = null

    override fun init(output: ExtractorOutput) = e.init(object : ExtractorOutput by output {
        override fun track(id: Int, type: Int): TrackOutput {
            val t = output.track(id, type)
            if (type != C.TRACK_TYPE_AUDIO) return t
            return object : TrackOutput by t {
                override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) {
                    t.sampleMetadata(tiempos?.tiempo(id, timeUs) ?: timeUs, flags, size, offset, cryptoData)
                }
            }
        }
    })

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int = e.read(Copia(input), seekPosition)

    /** Lo que lee el extractor, con copia de `hdrl` (empieza por «avih») y de `idx1` (tras su cabecera de 8 bytes). */
    private inner class Copia(private val i: ExtractorInput) : ExtractorInput by i {
        override fun readFully(target: ByteArray, offset: Int, length: Int) {
            i.readFully(target, offset, length)
            visto(target, offset, length)
        }

        override fun readFully(target: ByteArray, offset: Int, length: Int, allowEndOfInput: Boolean): Boolean =
            i.readFully(target, offset, length, allowEndOfInput).also { if (it) visto(target, offset, length) }
    }

    private fun visto(datos: ByteArray, desde: Int, largo: Int) {
        val previa = cabecera
        cabecera = if (largo == 8) datos.copyOfRange(desde, desde + 8) else null
        if (largo >= 4 && hdrl == null && datos.decodeToString(desde, desde + 4) == "avih") {
            hdrl = datos.copyOfRange(desde, desde + largo)
        } else if (previa != null && previa.decodeToString(0, 4) == "idx1" && tiempos == null) {
            val h = hdrl ?: return
            tiempos = TiemposAudioAvi.de(h, datos.copyOfRange(desde, desde + largo))
        }
    }
}
