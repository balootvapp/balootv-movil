package app.balootv.movil.trakt

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import app.balootv.movil.trakt.dto.TraktHistoryRemoveDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

/**
 * Solo en la debug, para limpiar después de probar «Visto» con Trakt real: quita del historial las reproducciones de
 * una película marcadas en la última hora (o desde `desde`, ISO UTC), por su id de reproducción, sin tocar las de
 * antes. Solo lo puede llamar adb (permiso `DUMP`):
 *
 * `adb shell am broadcast -n app.balootv.movil.debug/app.balootv.movil.trakt.DeshacerVisto --ei tmdb 603`
 */
class DeshacerVisto : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencias {
        fun api(): TraktApi
    }

    override fun onReceive(contexto: Context, intent: Intent) {
        val tmdb = intent.getIntExtra("tmdb", -1)
        if (tmdb <= 0) {
            Log.w(ETIQUETA, "Falta --ei tmdb")
            return
        }
        val desde = intent.getStringExtra("desde")?.let(Instant::parse) ?: Instant.now().minus(Duration.ofHours(1))
        val api = EntryPointAccessors.fromApplication(contexto, Dependencias::class.java).api()
        val pendiente = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val historial = api.getHistory(limit = 50).body().orEmpty()
                val ids = historial
                    .filter { it.movie?.ids?.tmdb == tmdb && (it.watchedAt?.let(Instant::parse) ?: Instant.EPOCH) >= desde }
                    .mapNotNull { it.id }
                if (ids.isEmpty()) {
                    Log.i(ETIQUETA, "Nada que quitar de la película $tmdb desde $desde")
                    return@launch
                }
                val respuesta = api.removeHistory(TraktHistoryRemoveDto(ids))
                Log.i(ETIQUETA, "Quitadas ${ids.size} reproducciones ($ids) de la película $tmdb: ${respuesta.code()}")
            } catch (e: Exception) {
                Log.w(ETIQUETA, "No se pudo deshacer: ${e.javaClass.simpleName}")
            } finally {
                pendiente.finish()
            }
        }
    }

    private companion object {
        const val ETIQUETA = "deshacer-visto"
    }
}
