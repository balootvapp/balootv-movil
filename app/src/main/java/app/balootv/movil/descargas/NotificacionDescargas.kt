package app.balootv.movil.descargas

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.balootv.cerebro.textos.Frases
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import app.balootv.movil.MainActivity
import app.balootv.movil.R
import app.balootv.movil.descargas.PermisoNotificaciones
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Las notificaciones de Descargas, en su canal (importancia baja: sin sonido). La de progreso va fija mientras baja,
 * con «Pausar» y «Cancelar»; al terminar, una que se puede quitar. Tocar cualquiera abre Descargas.
 */
@Singleton
class NotificacionDescargas @Inject constructor(
    @ApplicationContext private val contexto: Context,
    private val permiso: PermisoNotificaciones,
) {
    init {
        crearCanal()
        // El nombre del canal se ve en los ajustes de Android y se queda con el idioma en que se creó. Crearlo otra vez solo cambia el texto.
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch { Frases.enUso.drop(1).collect { crearCanal() } }
    }

    private fun crearCanal() {
        NotificationManagerCompat.from(contexto).createNotificationChannel(
            NotificationChannelCompat.Builder(CANAL, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(Frases.descargas.descargas)
                .setDescription(Frases.descargas.explicaCanal)
                .build(),
        )
    }

    fun progreso(d: Descarga?): Notification {
        val b = NotificationCompat.Builder(contexto, CANAL)
            .setSmallIcon(R.drawable.ic_download)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(abrir())
        if (d == null) return b.setContentTitle(Frases.descargas.preparandoLaDescarga).setProgress(0, 0, true).build()
        val nombre = listOfNotNull(d.titulo, TextosDescargas.episodio(d)).joinToString(" · ")
        b.setContentTitle(nombre).setContentText(TextosDescargas.estado(d))
        d.progreso?.let { b.setProgress(1000, (it * 1000).toInt(), false) } ?: b.setProgress(0, 0, true)
        b.addAction(0, Frases.descargas.pausar, accion(ReceptorDescargas.PAUSAR, d.id))
        b.addAction(0, Frases.descargas.cancelar, accion(ReceptorDescargas.CANCELAR, d.id))
        return b.build()
    }

    @SuppressLint("MissingPermission") // Lo mira `permiso` justo antes.
    fun terminada(titulo: String, episodio: String?) {
        if (!permiso.concedido()) return
        val n = NotificationCompat.Builder(contexto, CANAL)
            .setSmallIcon(R.drawable.ic_download_done)
            .setContentTitle(Frases.descargas.terminada(listOfNotNull(titulo, episodio).joinToString(" · ")))
            .setContentText(Frases.descargas.yaSePuedeVer)
            .setAutoCancel(true)
            .setContentIntent(abrir())
            .build()
        NotificationManagerCompat.from(contexto).notify(TERMINADA + titulo.hashCode() + (episodio?.hashCode() ?: 0), n)
    }

    private fun abrir(): PendingIntent = PendingIntent.getActivity(
        contexto, 0,
        Intent(contexto, MainActivity::class.java).putExtra(MainActivity.EXTRA_DESCARGAS, true)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun accion(que: String, id: String): PendingIntent = PendingIntent.getBroadcast(
        contexto, (que + id).hashCode(),
        Intent(contexto, ReceptorDescargas::class.java).setAction(que).putExtra(ReceptorDescargas.ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val CANAL = "descargas"
        const val ID = 4_001
        private const val TERMINADA = 4_100
    }
}

/** «Pausar» y «Cancelar» de la notificación: lo apunta en la base y la tarea lo ve al segundo. */
@AndroidEntryPoint
class ReceptorDescargas : BroadcastReceiver() {

    @Inject lateinit var repo: RepositorioDescargas

    override fun onReceive(contexto: Context, intent: Intent) {
        val id = intent.getStringExtra(ID) ?: return
        val pendiente = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    PAUSAR -> repo.pausar(id)
                    CANCELAR -> repo.borrar(id)
                }
            } finally {
                pendiente.finish()
            }
        }
    }

    companion object {
        const val PAUSAR = "app.balootv.movil.descargas.PAUSAR"
        const val CANCELAR = "app.balootv.movil.descargas.CANCELAR"
        const val ID = "id"
    }
}
