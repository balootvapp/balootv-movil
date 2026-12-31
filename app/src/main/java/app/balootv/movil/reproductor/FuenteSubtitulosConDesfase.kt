package app.balootv.movil.reproductor

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.StreamKey
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.exoplayer.FormatHolder
import androidx.media3.exoplayer.LoadingInfo
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.MediaPeriod
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.source.SampleStream
import androidx.media3.exoplayer.source.TrackGroupArray
import androidx.media3.exoplayer.source.WrappingMediaSource
import androidx.media3.exoplayer.source.cargaPerezosa
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.upstream.Allocator
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleExtractor
import app.balootv.cerebro.reproduccion.ColocacionSubtitulos
import java.io.IOException

/**
 * El arreglo de los subtítulos a mano al saltar. [RenderizadorConDesfase] pinta los subtítulos de
 * «ahora menos el desfase», pero al saltar el reproductor deja la cola de subtítulos en el punto del salto y tira los
 * de antes: con los subtítulos retrasados, los de esos segundos ya no estaban y se perdían. Esta envoltura hace que la
 * fuente de unos subtítulos de fuera (OpenSubtitles o los descargados) salte a «punto menos el desfase», y así siguen
 * ahí. Las marcas de tiempo de los subtítulos no se tocan (las corrige el renderizador) y a los demás les dice que
 * saltó al punto pedido, como espera `MergingMediaSource`.
 *
 * Los subtítulos que vienen dentro del vídeo van en la misma cola que la imagen y el sonido y no se pueden mover
 * aparte: con ellos, al saltar con el desfase puesto, aún se pierden los de esos segundos.
 *
 * Y si los de fuera no se pueden bajar, el vídeo sigue sin ellos ([PistaQueNoCorta]) y se avisa con [alFallar], desde
 * el hilo del reproductor.
 */
@OptIn(UnstableApi::class)
class FuenteSubtitulosConDesfase(fuente: MediaSource, private val alFallar: () -> Unit, private val colocacion: () -> ColocacionSubtitulos) : WrappingMediaSource(fuente) {

    override fun createPeriod(id: MediaSource.MediaPeriodId, allocator: Allocator, startPositionUs: Long): MediaPeriod =
        PeriodoConDesfase(mediaSource.createPeriod(id, allocator, desplazado(startPositionUs)), alFallar, ::desplazado)

    override fun releasePeriod(mediaPeriod: MediaPeriod) {
        mediaSource.releasePeriod((mediaPeriod as PeriodoConDesfase).dentro)
    }

    private fun desplazado(posicionUs: Long): Long = AjusteSalto.posicionSubtitulos(posicionUs, colocacion())
}

/** La cuenta de [FuenteSubtitulosConDesfase], sin Android. */
object AjusteSalto {
    /** Dónde tiene que saltar la cola de subtítulos para el punto [posicionUs] del vídeo: el punto menos el desfase, con su corrección. */
    fun posicionSubtitulos(posicionUs: Long, colocacion: ColocacionSubtitulos): Long =
        if (posicionUs == C.TIME_UNSET || posicionUs == C.TIME_END_OF_SOURCE) posicionUs
        else colocacion.enSubtitulosUs(posicionUs).coerceAtLeast(0)
}

/**
 * Una pista de subtítulos de fuera cuyo fallo al bajar no llega al reproductor, que pararía el vídeo entero como si fallara
 * el enlace. Desde ese momento se da por acabada.
 */
@OptIn(UnstableApi::class)
internal class PistaQueNoCorta(val dentro: SampleStream, private val fallada: () -> Boolean, private val alFallar: () -> Unit) : SampleStream {
    override fun isReady(): Boolean = fallada() || dentro.isReady

    override fun maybeThrowError() {
        if (fallada()) return
        try {
            dentro.maybeThrowError()
        } catch (_: IOException) {
            alFallar()
        }
    }

    override fun readData(formatHolder: FormatHolder, buffer: DecoderInputBuffer, readFlags: Int): Int {
        if (!fallada() || readFlags and SampleStream.FLAG_REQUIRE_FORMAT != 0) return dentro.readData(formatHolder, buffer, readFlags)
        buffer.setFlags(C.BUFFER_FLAG_END_OF_STREAM)
        return C.RESULT_BUFFER_READ
    }

    override fun skipData(positionUs: Long): Int = if (fallada()) 0 else dentro.skipData(positionUs)
}

/**
 * Un periodo que salta a otra posición ([desplazar]) pero responde con la pedida: lo que se lee sale igual, con sus
 * marcas de tiempo de siempre. Si sus subtítulos no se pueden bajar, avisa una vez con [alFallar] y deja de contar para lo
 * cargado, para que el vídeo no los espere; al elegirlos otra vez o al saltar se vuelve a intentar.
 */
@OptIn(UnstableApi::class)
internal class PeriodoConDesfase(val dentro: MediaPeriod, private val alFallar: () -> Unit = {}, private val desplazar: (Long) -> Long) : MediaPeriod, MediaPeriod.Callback {
    private var aviso: MediaPeriod.Callback? = null
    private var fallado = false

    private fun apuntarFallo() {
        if (fallado) return
        fallado = true
        alFallar()
    }

    override fun prepare(callback: MediaPeriod.Callback, positionUs: Long) {
        aviso = callback
        dentro.prepare(this, desplazar(positionUs))
    }

    override fun maybeThrowPrepareError() = dentro.maybeThrowPrepareError()
    override fun getTrackGroups(): TrackGroupArray = dentro.trackGroups
    override fun getStreamKeys(trackSelections: MutableList<ExoTrackSelection>): MutableList<StreamKey> = dentro.getStreamKeys(trackSelections)

    override fun selectTracks(
        selections: Array<out ExoTrackSelection?>,
        mayRetainStreamFlags: BooleanArray,
        streams: Array<SampleStream?>,
        streamResetFlags: BooleanArray,
        positionUs: Long,
    ): Long {
        // A lo de dentro se le devuelven sus pistas, sin la envoltura.
        val suyas = Array(streams.size) { i -> streams[i].let { if (it is PistaQueNoCorta) it.dentro else it } }
        dentro.selectTracks(selections, mayRetainStreamFlags, suyas, streamResetFlags, desplazar(positionUs))
        suyas.forEachIndexed { i, suya ->
            val antes = streams[i] as? PistaQueNoCorta
            if (suya != null && antes?.dentro === suya) return@forEachIndexed
            if (suya != null) fallado = false
            streams[i] = suya?.let { PistaQueNoCorta(it, { fallado }, ::apuntarFallo) }
        }
        return positionUs
    }

    override fun discardBuffer(positionUs: Long, toKeyframe: Boolean) = dentro.discardBuffer(desplazar(positionUs), toKeyframe)
    override fun readDiscontinuity(): Long = dentro.readDiscontinuity()

    override fun seekToUs(positionUs: Long): Long {
        fallado = false
        dentro.seekToUs(desplazar(positionUs))
        return positionUs
    }

    override fun getAdjustedSeekPositionUs(positionUs: Long, seekParameters: SeekParameters): Long = positionUs
    override fun getBufferedPositionUs(): Long = if (fallado) C.TIME_END_OF_SOURCE else dentro.bufferedPositionUs
    override fun getNextLoadPositionUs(): Long = if (fallado) C.TIME_END_OF_SOURCE else dentro.nextLoadPositionUs

    override fun continueLoading(loadingInfo: LoadingInfo): Boolean =
        !fallado && dentro.continueLoading(loadingInfo.buildUpon().setPlaybackPositionUs(desplazar(loadingInfo.playbackPositionUs)).build())

    override fun isLoading(): Boolean = !fallado && dentro.isLoading
    override fun reevaluateBuffer(positionUs: Long) = dentro.reevaluateBuffer(desplazar(positionUs))

    override fun onPrepared(mediaPeriod: MediaPeriod) {
        aviso?.onPrepared(this)
    }

    override fun onContinueLoadingRequested(source: MediaPeriod) {
        aviso?.onContinueLoadingRequested(this)
    }
}

/**
 * Las fuentes del reproductor: las de siempre ([base]) y, si el vídeo lleva subtítulos de fuera, cada uno en su
 * [FuenteSubtitulosConDesfase], hechos como los hace `DefaultMediaSourceFactory` (se leen al cargarlos). Si unos no se pueden
 * bajar, [alFallar] con el `id` que llevan, desde el hilo del reproductor.
 */
@OptIn(UnstableApi::class)
class FuentesConDesfase(
    private val base: MediaSource.Factory,
    private val datos: DataSource.Factory,
    private val alFallar: (String) -> Unit,
    private val colocacion: () -> ColocacionSubtitulos,
) : MediaSource.Factory by base {
    private val analizadores = DefaultSubtitleParserFactory()

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val externos = mediaItem.localConfiguration?.subtitleConfigurations.orEmpty()
        if (externos.isEmpty()) return base.createMediaSource(mediaItem)
        val principal = base.createMediaSource(mediaItem.buildUpon().setSubtitleConfigurations(emptyList()).build())
        val subtitulos = externos.map { FuenteSubtitulosConDesfase(subtitulos(it), { alFallar(it.id.orEmpty()) }, colocacion) }
        return MergingMediaSource(principal, *subtitulos.toTypedArray())
    }

    private fun subtitulos(s: MediaItem.SubtitleConfiguration): MediaSource {
        val formato = Format.Builder()
            .setSampleMimeType(s.mimeType)
            .setLanguage(s.language)
            .setSelectionFlags(s.selectionFlags)
            .setRoleFlags(s.roleFlags)
            .setLabel(s.label)
            .setId(s.id)
            .build()
        // Solo SubRip y los que entiende el analizador de Media3 (el único externo de la app es SubRip).
        require(analizadores.supportsFormat(formato)) { "Subtítulos que no se saben leer: ${s.mimeType}" }
        val leidos = formato.buildUpon()
            .setSampleMimeType(MimeTypes.APPLICATION_MEDIA3_CUES)
            .setCodecs(formato.sampleMimeType)
            .setCueReplacementBehavior(analizadores.getCueReplacementBehavior(formato))
            .build()
        val extractores = ExtractorsFactory { arrayOf<Extractor>(SubtitleExtractor(analizadores.create(formato), null)) }
        return ProgressiveMediaSource.Factory({ DatosConLetras(datos.createDataSource()) }, extractores)
            .cargaPerezosa(SubtitleExtractor.TRACK_ID, leidos)
            .createMediaSource(MediaItem.fromUri(s.uri))
    }
}
