package app.balootv.movil.reproductor

import android.content.Context
import android.content.SharedPreferences
import android.media.MediaCodecInfo
import android.media.MediaCodecInfo.CodecProfileLevel
import android.os.Build
import android.media.MediaCodecList
import android.media.MediaFormat
import app.balootv.cerebro.fuentes.CalidadAutomatica
import app.balootv.cerebro.fuentes.Preferencias

/**
 * Lo que decodifica el móvil, para que el motor no elija solo algo que no puede reproducir:
 * 4K si hay un decodificador HEVC por hardware que llegue a 2160 líneas, Dolby Vision si un decodificador admite los
 * perfiles de las fuentes ([DolbyVisionAdmitido]) y no ha fallado ya aquí sin remedio ([FallosDolbyVision]).
 * El audio no cuenta: lo que el móvil no decodifica (DTS, TrueHD) lo hace ffmpeg.
 */
object CapacidadesAparato {

    /** Donde se recuerda qué Dolby Vision falló aquí; sin [fijar] (las pruebas), no se recuerda nada. */
    @Volatile private var guardado: SharedPreferences? = null

    /** Lo recordado, leído una vez: el reproductor lo consulta con cada vídeo Dolby Vision. */
    @Volatile private var fallos = FallosDolbyVision()

    /** Al arrancar la app. */
    fun fijar(contexto: Context) {
        val g = contexto.getSharedPreferences("capacidades", Context.MODE_PRIVATE)
        // Lo de antes era «Dolby Vision no va» sin perfil: se olvida y se vuelve a probar por perfil.
        if (g.contains(DV_NO_VA_ANTES)) g.edit().remove(DV_NO_VA_ANTES).apply()
        fallos = FallosDolbyVision.de(g.getString(DV_FALLOS, null), Build.FINGERPRINT)
        guardado = g
    }

    fun fallosDolbyVision(): FallosDolbyVision = fallos

    /** Lo que ha fallado ahora, en el aparato (con la versión del sistema). */
    fun apuntar(nuevos: FallosDolbyVision) {
        fallos = nuevos
        guardado?.edit()?.putString(DV_FALLOS, nuevos.texto(Build.FINGERPRINT))?.apply()
    }

    /** Lo que decodifica, con el ajuste «Calidad automática» en [calidad] (las descargas van con la de fábrica). */
    fun preferencias(calidad: CalidadAutomatica = CalidadAutomatica.EQUILIBRADA): Preferencias = decodifica().con(calidad)

    private fun decodifica(): Preferencias {
        val codecs = runCatching { MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filterNot { it.isEncoder } }
            .getOrDefault(emptyList())
        val alto = if (codecs.any { soporta4k(it) }) 2160 else 1080
        val dv = !fallos.noVa && DolbyVisionAdmitido.admite(perfilesDolbyVision(codecs), alto)
        return Preferencias(altoMaximo = alto, dolbyVision = dv).con(idiomasEnUso())
    }

    /** Los perfiles y niveles de Dolby Vision que dicen admitir los decodificadores del aparato. */
    private fun perfilesDolbyVision(codecs: List<MediaCodecInfo>): List<Pair<Int, Int>> = codecs.flatMap { c ->
        runCatching {
            if (c.supportedTypes.none { it.equals(MediaFormat.MIMETYPE_VIDEO_DOLBY_VISION, true) }) return@runCatching emptyList()
            c.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_DOLBY_VISION).profileLevels.map { it.profile to it.level }
        }.getOrDefault(emptyList())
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
            it.profile == CodecProfileLevel.HEVCProfileMain10 &&
                it.level >= CodecProfileLevel.HEVCMainTierLevel51
        }
        main10 && caps.videoCapabilities.areSizeAndRateSupported(3840, 2160, 24.0)
    }.getOrDefault(false)

    /** Tras un fallo del decodificador: solo lo que cualquier móvil puede (también con «Calidad automática» en Máxima). */
    fun prudentes(calidad: CalidadAutomatica = CalidadAutomatica.EQUILIBRADA): Preferencias =
        preferencias(calidad).copy(altoMaximo = 1080, dolbyVision = false)

    private const val DV_NO_VA_ANTES = "dolby_vision_no_va"
    private const val DV_FALLOS = "dolby_vision_fallos"
}

/**
 * Si el aparato puede con el Dolby Vision de las fuentes, por los perfiles que declaran sus decodificadores (no basta
 * con que uno diga «Dolby Vision»: hay tablets que lo dicen y luego rechazan el de las fuentes). Las fuentes son de
 * perfil 5 o 8 (una sola capa, HEVC); el 7 (doble capa, el de los discos) no se da por admitido aunque se declare.
 * Con 4K ([altoMaximo] 2160), el nivel tiene que llegar a 2160p; si no, basta con 1080p.
 */
object DolbyVisionAdmitido {

    private val PERFILES = setOf(CodecProfileLevel.DolbyVisionProfileDvheStn, CodecProfileLevel.DolbyVisionProfileDvheSt)

    /** [perfiles]: pares (perfil, nivel) de `CodecProfileLevel`. */
    fun admite(perfiles: List<Pair<Int, Int>>, altoMaximo: Int): Boolean {
        val nivelMinimo = if (altoMaximo >= 2160) CodecProfileLevel.DolbyVisionLevelUhd24 else CodecProfileLevel.DolbyVisionLevelFhd24
        return perfiles.any { (perfil, nivel) -> perfil in PERFILES && nivel >= nivelMinimo }
    }
}
