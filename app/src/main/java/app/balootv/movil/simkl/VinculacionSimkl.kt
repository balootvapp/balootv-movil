package app.balootv.movil.simkl

import app.balootv.cerebro.simkl.FalloVinculo
import app.balootv.cerebro.simkl.SesionSimkl
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.trakt.EstadoVinculacion
import app.balootv.movil.trakt.sigueEsperando
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

/** Lo que hace `VinculoSimkl.vincular` de `:cerebro`: enseña el código con el primer argumento y devuelve la sesión. */
typealias Vincular = suspend (alCodigo: suspend (codigo: String, url: String, urlCompleta: String?, caducaEn: Instant) -> Unit) -> SesionSimkl

/**
 * La vinculación de SIMKL con los mismos estados que la de Trakt, para la misma pantalla. [vincular] pide el código y
 * pregunta hasta que se aprueba (o falla con un mensaje ya dicho para el usuario); con la sesión, [alVincular] la
 * guarda (desvinculando Trakt) y sube lo pendiente. Sin identificador de la app al compilar, ni empieza.
 */
class VinculacionSimkl(
    private val disponible: Boolean,
    private val vincular: Vincular,
    private val scope: CoroutineScope,
    private val ahora: () -> Instant,
    private val alVincular: suspend (SesionSimkl) -> Unit,
) {
    private val _estado = MutableStateFlow<EstadoVinculacion>(EstadoVinculacion.Inactiva)
    val estado: StateFlow<EstadoVinculacion> = _estado.asStateFlow()

    private var trabajo: Job? = null

    /** El trabajo que está guardando la sesión nueva, que ya no se corta; null si ninguno. */
    private var guardando: Job? = null

    /** Al entrar en la pantalla: con una espera viva se queda con su código; si no, pide uno. */
    fun abrir() {
        if (!estado.value.sigueEsperando(trabajo, ahora())) empezar()
    }

    fun cancelar() {
        trabajo?.cancel()
        trabajo = null
        _estado.value = EstadoVinculacion.Inactiva
    }

    /** Como [cancelar], pero espera a que acabe lo que se estuviera guardando. */
    suspend fun cancelarYEsperar() {
        val aMedioGuardar = guardando
        cancelar()
        aMedioGuardar?.join()
    }

    /** Pide un código nuevo y empieza a preguntar; si ya había una vinculación en marcha, la sustituye. */
    fun empezar() {
        cancelar()
        if (!disponible) {
            _estado.value = EstadoVinculacion.Error(Escrito { NO_DISPONIBLE })
            return
        }
        trabajo = scope.launch {
            val final = try {
                val sesion = vincular { codigo, url, urlCompleta, caducaEn ->
                    _estado.value = EstadoVinculacion.Esperando(codigo, url, caducaEn, INTERVALO_S, urlCompleta ?: url)
                }
                // Entero o nada: cortado a medias se quedaría sin sesión, o con la de los dos servicios.
                ensureActive()
                guardando = coroutineContext.job
                try {
                    withContext(NonCancellable) { alVincular(sesion) }
                } finally {
                    guardando = null
                }
                EstadoVinculacion.Vinculada(sesion.usuario)
            } catch (e: CancellationException) {
                throw e
            } catch (e: FalloVinculo) {
                EstadoVinculacion.Error(Escrito { e.message ?: OTRO })
            } catch (e: Exception) {
                EstadoVinculacion.Error(Escrito { OTRO })
            }
            ensureActive()
            _estado.value = final
        }
    }

    companion object {
        val NO_DISPONIBLE: String get() = Frases.cuentas.simklNoDisponible
        val OTRO: String get() = Frases.cuentas.simklSinVincularse
        private const val INTERVALO_S = 5
    }
}
