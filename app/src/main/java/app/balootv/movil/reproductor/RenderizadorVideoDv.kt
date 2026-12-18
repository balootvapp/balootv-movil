package app.balootv.movil.reproductor

import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaFormat
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer

/**
 * Lo que el reproductor y su renderizador de vídeo comparten del Dolby Vision que suena (se lee en el hilo del
 * reproductor): [forzarCapaBase] lo pone el reproductor al reintentar la misma fuente tras fallar el decodificador de
 * Dolby Vision; [capaBase] lo pone el renderizador cuando ha elegido el HEVC.
 */
class DolbyVisionEnCurso {
    @Volatile var forzarCapaBase = false
    @Volatile var capaBase = false
}

/**
 * El renderizador de vídeo del móvil con los decodificadores en el orden de [OrdenDecodificadoresDv]: un Dolby Vision
 * de perfil 7 u 8 que el decodificador de Dolby Vision no admite, o que ya falló en él, va por la capa base con el
 * HEVC (se ve en HDR10 o SDR). Lo hace la app de la tele igual (balootv-tele, 49c2327), allí solo con el perfil 8.
 * Cada decisión deja una línea `BalooTV/DV` en el registro.
 */
@OptIn(UnstableApi::class)
class RenderizadorVideoDv(builder: MediaCodecVideoRenderer.Builder, private val dv: DolbyVisionEnCurso) : MediaCodecVideoRenderer(builder) {

    override fun getDecoderInfos(
        mediaCodecSelector: MediaCodecSelector,
        format: Format,
        requiresSecureDecoder: Boolean,
    ): List<MediaCodecInfo> {
        val lista = super.getDecoderInfos(mediaCodecSelector, format, requiresSecureDecoder)
        if (format.sampleMimeType != MimeTypes.VIDEO_DOLBY_VISION) {
            dv.capaBase = false
            return lista
        }
        val perfil = PerfilDolbyVision.de(format.codecs)
        val porCapaBase = dv.forzarCapaBase || CapacidadesAparato.fallosDolbyVision().porCapaBase(perfil)
        // Para un HEVC, la capa base: el mismo vídeo sin la parte Dolby Vision.
        val comoHevc = format.buildUpon().setSampleMimeType(MimeTypes.VIDEO_H265).setCodecs(null).build()
        val esDv = { c: MediaCodecInfo -> c.codecMimeType == MimeTypes.VIDEO_DOLBY_VISION }
        val admite = { c: MediaCodecInfo -> runCatching { c.isFormatSupported(if (esDv(c)) format else comoHevc) }.getOrDefault(false) }
        // El mismo componente puede ser el de Dolby Vision y el HEVC (mismo nombre): como HEVC solo sobra si ya está
        // en la lista como HEVC.
        val hevc = {
            runCatching { MediaCodecUtil.getDecoderInfos(MimeTypes.VIDEO_H265, requiresSecureDecoder, false) }
                .getOrDefault(emptyList())
                .filter { h -> lista.none { it.name == h.name && it.codecMimeType == h.codecMimeType } }
        }
        val alto = if (format.width > 1920) maxOf(format.height, 2160) else format.height
        val ordenada = OrdenDecodificadoresDv.ordenar(perfil, lista, esDv, admite, hevc, porCapaBase, ::porHardware, alto)
        val primero = ordenada.firstOrNull()
        // Sin ninguno tras un fallo (solo quedaba el de software con un 4K), ya iba por la capa base: no se reintenta.
        dv.capaBase = (primero != null && !esDv(primero)) || (ordenada.isEmpty() && porCapaBase)
        Log.i(
            TAG,
            "Dolby Vision ${format.codecs} perfil $perfil ${format.width}x${format.height}: " +
                (if (dv.capaBase) "capa base con " else "decodificador ") + "${primero?.name}" +
                (if (porCapaBase) " (falló antes con el de Dolby Vision)" else "") +
                " · admiten: ${ordenada.filter(admite).map { it.name }}" +
                " · orden: ${ordenada.map { "${it.name}(${if (esDv(it)) "dv" else "hevc"}${if (porHardware(it)) "" else ",software"})" }}",
        )
        return ordenada
    }

    override fun getMediaFormat(
        format: Format,
        codecMimeType: String,
        codecMaxValues: CodecMaxValues,
        codecOperatingRate: Float,
        deviceNeedsNoPostProcessWorkaround: Boolean,
        tunnelingAudioSessionId: Int,
    ): MediaFormat {
        val f = super.getMediaFormat(
            format, codecMimeType, codecMaxValues, codecOperatingRate, deviceNeedsNoPostProcessWorkaround, tunnelingAudioSessionId,
        )
        // Con Dolby Vision se pone su perfil (7 u 8 de Dolby Vision); a un HEVC se le dice el suyo, el de la capa base.
        if (format.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION && codecMimeType == MimeTypes.VIDEO_H265) {
            f.setInteger(MediaFormat.KEY_PROFILE, CodecProfileLevel.HEVCProfileMain10)
        }
        return f
    }

    private fun porHardware(c: MediaCodecInfo): Boolean =
        !c.softwareOnly && !c.name.startsWith("c2.android.") && !c.name.startsWith("OMX.google.")

    companion object {
        const val TAG = "BalooTV/DV"
    }
}
