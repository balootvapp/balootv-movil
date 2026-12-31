package app.balootv.movil.trakt

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * La única tarea en segundo plano de la app: sube la cola de escrituras a Trakt y muere al terminar. Sin red o
 * con Trakt caído, `Result.retry()` con espera exponencial desde 30 s; con la sesión caducada o sin nada que subir,
 * termina. Si algo subió, vuelve a leer las listas para que Mi lista y la ficha enseñen lo que ya tiene Trakt.
 */
@HiltWorker
class SubidaTrabajo @AssistedInject constructor(
    @Assisted contexto: Context,
    @Assisted parametros: WorkerParameters,
    private val cola: ColaEscrituras,
    private val repo: RepositorioTrakt,
) : CoroutineWorker(contexto, parametros) {

    override suspend fun doWork(): Result {
        val fin = subirTodo(cola::vaciar)
        Log.i(Subida.NOMBRE, "Subidas: ${fin.subidas}; reintentar: ${fin.reintentar}")
        if (fin.subidas > 0) {
            try {
                repo.refrescarTrasSubir()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Lo leerá Mi lista al abrirse o al tirar hacia abajo.
            }
        }
        return if (fin.reintentar) Result.retry() else Result.success()
    }
}

/** Lo que dejó una subida entera: cuántas operaciones subieron y si hay que volver a intentarlo. */
data class FinSubida(val subidas: Int, val reintentar: Boolean)

/**
 * Vacía la cola otra vez mientras la vuelta anterior haya subido algo y quede algo (lo que se encoló mientras tanto).
 * Una vuelta que no sube nada (sesión caducada, un 4xx) termina aunque queden: la siguiente subida lo intentará.
 */
suspend fun subirTodo(vaciar: suspend () -> ResultadoVaciado): FinSubida {
    var subidas = 0
    while (true) {
        val vuelta = vaciar()
        subidas += vuelta.subidas
        if (vuelta.reintentar) return FinSubida(subidas, reintentar = true)
        if (vuelta.pendientes == 0 || vuelta.subidas == 0) return FinSubida(subidas, reintentar = false)
    }
}

/** Programar la subida; una interfaz para que las pruebas JVM lo cuenten sin WorkManager. */
interface ProgramadorSubida {
    fun programar()
}

class ProgramadorWorkManager @Inject constructor(@ApplicationContext private val contexto: Context) : ProgramadorSubida {
    override fun programar() = Subida.programar(contexto)
}

object Subida {
    const val NOMBRE = "subida-trakt"

    /**
     * Una tarea única con nombre: urgente si hay cupo (si no, normal), solo con red. La política la decide [politica]
     * con lo que haya ya (se pregunta a WorkManager fuera del hilo principal).
     */
    fun programar(contexto: Context) {
        val peticion = OneTimeWorkRequestBuilder<SubidaTrabajo>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag(NOMBRE)
            .build()
        val trabajos = WorkManager.getInstance(contexto)
        alcance.launch {
            val actuales = runCatching { trabajos.getWorkInfosForUniqueWork(NOMBRE).get() }.getOrDefault(emptyList())
            trabajos.enqueueUniqueWork(NOMBRE, politica(actuales.map { it.state to it.runAttemptCount }), peticion)
        }
    }

    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Con [actuales] (estado e intentos de las tareas que ya hay): si la que hay está esperando su reintento (falló sin
     * red y WorkManager la tiene en espera, hasta horas) y ninguna corre, la nueva la sustituye, que no espere detrás. Si
     * no, la nueva va detrás de la que corre, o la sustituye si ya acabó, falló o se canceló.
     */
    fun politica(actuales: List<Pair<WorkInfo.State, Int>>): ExistingWorkPolicy {
        val corriendo = actuales.any { it.first == WorkInfo.State.RUNNING }
        val esperandoReintento = actuales.any { it.first == WorkInfo.State.ENQUEUED && it.second > 0 }
        return if (!corriendo && esperandoReintento) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.APPEND_OR_REPLACE
    }
}
