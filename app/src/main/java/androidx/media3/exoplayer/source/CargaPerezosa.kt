package androidx.media3.exoplayer.source

import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi

/**
 * La carga perezosa de unos subtítulos de fuera, como la hace `DefaultMediaSourceFactory`: el vídeo arranca sin esperar
 * a que bajen y, si fallan, solo se pierde esa pista. Media3 la tiene sin publicar (paquete), por eso este fichero va
 * en su paquete; si cambia al actualizar Media3, deja de compilar (no falla en silencio). Lo usa
 * `app.balootv.movil.reproductor.FuentesConDesfase`.
 */
@OptIn(UnstableApi::class)
internal fun ProgressiveMediaSource.Factory.cargaPerezosa(pista: Int, formato: Format): ProgressiveMediaSource.Factory =
    enableLazyLoadingWithSingleTrack(pista, formato)
