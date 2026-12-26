package app.balootv.movil.reproductor

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.StreamKey
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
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
 */
@OptIn(UnstableApi::class)
class FuenteSubtitulosConDesfase(fuente: MediaSource, private val desfaseMs: () -> Long) : WrappingMediaSource(fuente) {

    override fun createPeriod(id: MediaSource.MediaPeriodId, allocator: Allocator, startPositionUs: Long): MediaPeriod =
        PeriodoConDesfase(mediaSource.createPeriod(id, allocator, desplazado(startPositionUs)), ::desplazado)

    override fun releasePeriod(mediaPeriod: MediaPeriod) {
        mediaSource.releasePeriod((mediaPeriod as PeriodoConDesfase).dentro)
    }

    private fun desplazado(posicionUs: Long): Long = AjusteSalto.posicionSubtitulos(posicionUs, desfaseMs())
}

/** La cuenta de [FuenteSubtitulosConDesfase], sin Android. */
object AjusteSalto {
    /** Dónde tiene que saltar la cola de subtítulos para el punto [posicionUs] del vídeo: el punto menos el desfase. */
    fun posicionSubtitulos(posicionUs: Long, desfaseMs: Long): Long =
        if (posicionUs == C.TIME_UNSET || posicionUs == C.TIME_END_OF_SOURCE) posicionUs
        else (posicionUs - desfaseMs * 1000).coerceAtLeast(0)
}

/**
 * Un periodo que salta a otra posición ([desplazar]) pero responde con la pedida: lo que se lee sale igual, con sus
 * marcas de tiempo de siempre.
 */
@OptIn(UnstableApi::class)
internal class PeriodoConDesfase(val dentro: MediaPeriod, private val desplazar: (Long) -> Long) : MediaPeriod, MediaPeriod.Callback {
    private var aviso: MediaPeriod.Callback? = null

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
        dentro.selectTracks(selections, mayRetainStreamFlags, streams, streamResetFlags, desplazar(positionUs))
        return positionUs
    }

    override fun discardBuffer(positionUs: Long, toKeyframe: Boolean) = dentro.discardBuffer(desplazar(positionUs), toKeyframe)
    override fun readDiscontinuity(): Long = dentro.readDiscontinuity()

    override fun seekToUs(positionUs: Long): Long {
        dentro.seekToUs(desplazar(positionUs))
        return positionUs
    }

    override fun getAdjustedSeekPositionUs(positionUs: Long, seekParameters: SeekParameters): Long = positionUs
    override fun getBufferedPositionUs(): Long = dentro.bufferedPositionUs
    override fun getNextLoadPositionUs(): Long = dentro.nextLoadPositionUs

    override fun continueLoading(loadingInfo: LoadingInfo): Boolean =
        dentro.continueLoading(loadingInfo.buildUpon().setPlaybackPositionUs(desplazar(loadingInfo.playbackPositionUs)).build())

    override fun isLoading(): Boolean = dentro.isLoading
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
 * [FuenteSubtitulosConDesfase], hechos como los hace `DefaultMediaSourceFactory` (se leen al cargarlos).
 */
@OptIn(UnstableApi::class)
class FuentesConDesfase(
    private val base: MediaSource.Factory,
    private val datos: DataSource.Factory,
    private val desfaseMs: () -> Long,
) : MediaSource.Factory by base {
    private val analizadores = DefaultSubtitleParserFactory()

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val externos = mediaItem.localConfiguration?.subtitleConfigurations.orEmpty()
        if (externos.isEmpty()) return base.createMediaSource(mediaItem)
        val principal = base.createMediaSource(mediaItem.buildUpon().setSubtitleConfigurations(emptyList()).build())
        val subtitulos = externos.map { FuenteSubtitulosConDesfase(subtitulos(it), desfaseMs) }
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
        return ProgressiveMediaSource.Factory(datos, extractores)
            .cargaPerezosa(SubtitleExtractor.TRACK_ID, leidos)
            .createMediaSource(MediaItem.fromUri(s.uri))
    }
}
