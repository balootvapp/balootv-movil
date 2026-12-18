package app.balootv.movil.reproductor

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.text.CueDecoder
import androidx.media3.extractor.text.SubtitleExtractor
import androidx.media3.extractor.text.SubtitleParser
import java.io.EOFException

/**
 * Los extractores de [base], con una copia del texto de cada pista de subtítulos del vídeo según se extrae:
 * así se lee una pista «Castellano» aunque no esté en pantalla (con audio castellano solo se ven los forzados)
 * y se ve si es de traductor o latina. No baja nada aparte ni retrasa el arranque: lee lo que el reproductor ya baja
 * para el búfer, un poco por delante de lo que suena. [alLeer] recibe el `id` del formato de la pista (el mismo que
 * luego da `Tracks`) y las líneas de cada bloque, desde el hilo de carga.
 *
 * Media3 pasa los subtítulos de dentro a su formato propio al extraer («application/x-media3-cues», `CueDecoder`);
 * lo que no llega así (subtítulos de imagen, o con esa conversión apagada) pasa sin tocar. Los subtítulos de fuera
 * (`SubtitleExtractor`) ya se leen enteros al bajarlos y no se copian.
 */
@OptIn(UnstableApi::class)
class ExtractoresConLectura(
    private val base: ExtractorsFactory,
    private val alLeer: (idFormato: String, lineas: List<String>) -> Unit,
) : ExtractorsFactory {

    override fun createExtractors(): Array<Extractor> = base.createExtractors().map(::envolver).toTypedArray()

    override fun createExtractors(uri: Uri, responseHeaders: Map<String, List<String>>): Array<Extractor> =
        base.createExtractors(uri, responseHeaders).map(::envolver).toTypedArray()

    @Deprecated("Como en ExtractorsFactory")
    @Suppress("DEPRECATION")
    override fun experimentalSetTextTrackTranscodingEnabled(enabled: Boolean): ExtractorsFactory =
        apply { base.experimentalSetTextTrackTranscodingEnabled(enabled) }

    override fun setSubtitleParserFactory(factory: SubtitleParser.Factory): ExtractorsFactory =
        apply { base.setSubtitleParserFactory(factory) }

    override fun experimentalSetCodecsToParseWithinGopSampleDependencies(codecFlags: Int): ExtractorsFactory =
        apply { base.experimentalSetCodecsToParseWithinGopSampleDependencies(codecFlags) }

    private fun envolver(e: Extractor): Extractor =
        if (e.underlyingImplementation is SubtitleExtractor) e else ConLectura(e, alLeer)
}

@OptIn(UnstableApi::class)
private class ConLectura(private val e: Extractor, private val alLeer: (String, List<String>) -> Unit) : Extractor by e {
    private val copias = mutableListOf<CopiaTexto>()

    override fun init(output: ExtractorOutput) = e.init(object : ExtractorOutput by output {
        override fun track(id: Int, type: Int): TrackOutput {
            val t = output.track(id, type)
            if (type != C.TRACK_TYPE_TEXT) return t
            return CopiaTexto(t, alLeer).also { copias += it }
        }
    })

    override fun seek(position: Long, timeUs: Long) {
        copias.forEach { it.olvidar() }
        e.seek(position, timeUs)
    }
}

/**
 * Pasa cada muestra de una pista de texto a la de verdad y, si es de Media3, apunta sus líneas. [decodificar] saca las
 * líneas de una muestra (en la app, `CueDecoder`; en las pruebas, uno de mentira: `CueDecoder` necesita Android).
 */
@OptIn(UnstableApi::class)
internal class CopiaTexto(
    private val t: TrackOutput,
    private val alLeer: (String, List<String>) -> Unit,
    private val decodificar: (timeUs: Long, datos: ByteArray, desde: Int, largo: Int) -> List<String> = ::lineasCues,
) : TrackOutput by t {
    private var idFormato: String? = null
    private var copiar = false
    private var pendiente = ByteArray(0)
    private var largo = 0

    fun olvidar() {
        largo = 0
    }

    override fun format(format: Format) {
        idFormato = format.id
        copiar = format.id != null && format.sampleMimeType == MimeTypes.APPLICATION_MEDIA3_CUES
        t.format(format)
    }

    // Las formas cortas son métodos por defecto de Java: con `by t` irían directas a [t], sin pasar por la copia.
    override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean): Int =
        sampleData(input, length, allowEndOfInput, TrackOutput.SAMPLE_DATA_PART_MAIN)

    override fun sampleData(data: ParsableByteArray, length: Int) = sampleData(data, length, TrackOutput.SAMPLE_DATA_PART_MAIN)

    override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean, sampleDataPart: Int): Int {
        if (!copiar) return t.sampleData(input, length, allowEndOfInput, sampleDataPart)
        val trozo = ByteArray(length)
        val leidos = input.read(trozo, 0, length)
        if (leidos == C.RESULT_END_OF_INPUT) {
            if (allowEndOfInput) return C.RESULT_END_OF_INPUT
            throw EOFException()
        }
        guardar(trozo, leidos)
        t.sampleData(ParsableByteArray(trozo, leidos), leidos, sampleDataPart)
        return leidos
    }

    override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) {
        if (copiar) {
            val trozo = ByteArray(length)
            val desde = data.position
            data.readBytes(trozo, 0, length)
            data.position = desde
            guardar(trozo, length)
        }
        t.sampleData(data, length, sampleDataPart)
    }

    override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) {
        if (copiar) leerMuestra(timeUs, size, offset)
        t.sampleMetadata(timeUs, flags, size, offset, cryptoData)
    }

    private fun guardar(trozo: ByteArray, n: Int) {
        if (largo + n > pendiente.size) pendiente = pendiente.copyOf(maxOf(largo + n, pendiente.size * 2, 4096))
        System.arraycopy(trozo, 0, pendiente, largo, n)
        largo += n
    }

    /** La muestra son los [size] bytes que acaban [offset] antes del final de lo copiado; lo de antes ya no sirve. */
    private fun leerMuestra(timeUs: Long, size: Int, offset: Int) {
        val fin = largo - offset
        val inicio = fin - size
        if (inicio < 0 || fin > largo) {
            largo = 0
            return
        }
        val id = idFormato
        runCatching {
            val lineas = decodificar(timeUs, pendiente, inicio, size).filter { it.isNotBlank() }
            if (id != null && lineas.isNotEmpty()) alLeer(id, lineas)
        }
        // Se queda solo lo que va después de esta muestra (lo de la siguiente).
        System.arraycopy(pendiente, fin, pendiente, 0, offset)
        largo = offset
    }
}

/** Las líneas de una muestra de subtítulos de Media3 («application/x-media3-cues»). */
@OptIn(UnstableApi::class)
private fun lineasCues(timeUs: Long, datos: ByteArray, desde: Int, largo: Int): List<String> =
    CueDecoder().decode(timeUs, datos, desde, largo).cues.mapNotNull { it.text?.toString() }.flatMap { it.lines() }
