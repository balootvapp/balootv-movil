package app.balootv.movil.reproductor

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * La notificación de medios y los botones de los auriculares mientras la pantalla del reproductor está abierta. Vive
 * lo que vive el reproductor: cuando la pantalla lo suelta, se cierra.
 */
@AndroidEntryPoint
class ServicioReproduccion : MediaSessionService() {

    @Inject lateinit var reproduccion: Reproduccion

    private var sesion: MediaSession? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        reproduccion.observar { p ->
            if (p == null) {
                sesion?.let { removeSession(it); it.release() }
                sesion = null
                stopSelf()
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        sesion?.let { return it }
        val p = reproduccion.actual ?: return null
        val volver = PendingIntent.getActivity(
            this, 0,
            Intent(this, ActividadReproductor::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return MediaSession.Builder(this, p).setSessionActivity(volver).build().also { sesion = it }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        reproduccion.actual?.pause()
        stopSelf()
    }

    override fun onDestroy() {
        reproduccion.observar(null)
        sesion?.release()
        sesion = null
        super.onDestroy()
    }
}
