package app.balootv.movil

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import app.balootv.cerebro.fuentes.AlmacenComprobacionesFichero
import app.balootv.cerebro.fuentes.ComprobacionesIdioma
import app.balootv.cerebro.fuentes.Origenes
import app.balootv.cerebro.reproduccion.SubtitulosDeFuera
import app.balootv.movil.datos.OperacionPendienteDao
import app.balootv.movil.descargas.RepositorioDescargas
import app.balootv.movil.reproductor.AlmacenFuentes
import app.balootv.movil.reproductor.CapacidadesAparato
import app.balootv.movil.reproductor.ClaveServicio
import app.balootv.movil.reproductor.carpetaSubtitulos
import app.balootv.movil.trakt.ProgramadorSubida
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Aplicación de BalooTV en el móvil: punto de entrada de Hilt. WorkManager se crea aquí con la fábrica de Hilt (en el
 * manifest se quita su arranque automático) y, al abrir, se programa la subida si quedó algo por subir y siguen
 * las descargas que quedaron a medias.
 */
@HiltAndroidApp
class BalooTVMovil : Application(), Configuration.Provider {

    @Inject lateinit var fabricaTrabajos: HiltWorkerFactory
    // El DAO y no la cola: al arrancar no hace falta montar el cliente de Trakt en el hilo principal.
    @Inject lateinit var operaciones: OperacionPendienteDao
    @Inject lateinit var subida: ProgramadorSubida
    @Inject lateinit var claveServicio: ClaveServicio
    @Inject lateinit var fuentes: AlmacenFuentes
    @Inject lateinit var descargas: RepositorioDescargas

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(fabricaTrabajos).build()

    override fun onCreate() {
        // Antes que nada del motor: la lista de orígenes configurable al compilar.
        Origenes.fijar(Origenes.leer(BuildConfig.ORIGENES))
        // Lo comprobado al reproducir (qué audio traía de verdad cada enlace), en los datos de la app.
        ComprobacionesIdioma.fijar(AlmacenComprobacionesFichero(java.io.File(filesDir, "comprobaciones-idioma.txt")))
        super.onCreate()
        // Lo que se ha visto que este aparato no decodifica (Dolby Vision que falló), antes de la primera búsqueda.
        CapacidadesAparato.fijar(this)
        val arranque = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        // Los subtítulos leídos de otras veces no sirven ya; aparte, por si lo demás falla.
        arranque.launch { SubtitulosDeFuera.vaciar(carpetaSubtitulos(this@BalooTVMovil)) }
        arranque.launch {
            claveServicio.cargar()
            fuentes.cargar()
            if (operaciones.porSubir() > 0) subida.programar()
            // Lo que quedó a medias o en cola (la app se cerró, el móvil se reinició) sigue bajando.
            descargas.seguirSiHace()
        }
    }
}
