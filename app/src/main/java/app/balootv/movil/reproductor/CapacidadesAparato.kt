package app.balootv.movil.reproductor

import android.media.MediaCodecInfo
import android.os.Build
import android.media.MediaCodecList
import android.media.MediaFormat
import app.balootv.cerebro.fuentes.Preferencias

/**
 * Lo que decodifica el móvil, para que el motor no elija solo algo que no puede reproducir:
 * 4K si hay un decodificador HEVC por hardware que llegue a 2160 líneas, Dolby Vision si hay decodificador de DV.
 * El audio no cuenta: lo que el móvil no decodifica (DTS, TrueHD) lo hace ffmpeg.
 */
object CapacidadesAparato {

    fun preferencias(): Preferencias {
        val codecs = runCatching { MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filterNot { it.isEncoder } }
            .getOrDefault(emptyList())
        val alto = if (codecs.any { soporta4k(it) }) 2160 else 1080
        val dv = codecs.any { c -> c.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_DOLBY_VISION, true) } }
        return Preferencias(altoMaximo = alto, dolbyVision = dv)
    }

    /** Antes de Android 10 no se puede preguntar: los decodificadores por software de Android empiezan por esto. */
    private fun porHardware(c: MediaCodecInfo): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) c.isHardwareAccelerated
        else !c.name.startsWith("OMX.google.") && !c.name.startsWith("c2.android.")

    private fun soporta4k(c: MediaCodecInfo): Boolean = runCatching {
        if (!porHardware(c) || c.supportedTypes.none { it.equals(MediaFormat.MIMETYPE_VIDEO_HEVC, true) }) {
            return@runCatching false
        }
        val caps = c.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_HEVC)
        // El 4K de las fuentes es HEVC Main 10 (HDR) de nivel 5.1: decir «llego a 2160» no basta (el emulador lo dice
        // y luego no puede).
        val main10 = caps.profileLevels.any {
            it.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10 &&
                it.level >= MediaCodecInfo.CodecProfileLevel.HEVCMainTierLevel51
        }
        main10 && caps.videoCapabilities.areSizeAndRateSupported(3840, 2160, 24.0)
    }.getOrDefault(false)

    /** Tras un fallo del decodificador: solo lo que cualquier móvil puede. */
    fun prudentes(): Preferencias = preferencias().copy(altoMaximo = 1080, dolbyVision = false)
}
