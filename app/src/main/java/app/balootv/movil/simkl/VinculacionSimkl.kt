package app.balootv.movil.simkl

import app.balootv.cerebro.simkl.FalloVinculo
import app.balootv.cerebro.simkl.SesionSimkl
import app.balootv.movil.trakt.EstadoVinculacion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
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
    private val alVincular: suspend (SesionSimkl) -> Unit,
) {
    private val _estado = MutableStateFlow<EstadoVinculacion>(EstadoVinculacion.Inactiva)
    val estado: StateFlow<EstadoVinculacion> = _estado.asStateFlow()

    private var trabajo: Job? = null

    /** Pide un código nuevo y empieza a preguntar; si ya había una vinculación en marcha, la sustituye. */
    fun empezar() {
        trabajo?.cancel()
        if (!disponible) {
            _estado.value = EstadoVinculacion.Error(NO_DISPONIBLE)
            return
        }
        _estado.value = EstadoVinculacion.Inactiva
        trabajo = scope.launch {
            _estado.value = try {
                val sesion = vincular { codigo, url, urlCompleta, caducaEn ->
                    _estado.value = EstadoVinculacion.Esperando(codigo, url, caducaEn, INTERVALO_S, urlCompleta ?: url)
                }
                alVincular(sesion)
                EstadoVinculacion.Vinculada(sesion.usuario)
            } catch (e: CancellationException) {
                throw e
            } catch (e: FalloVinculo) {
                EstadoVinculacion.Error(e.message ?: OTRO)
            } catch (e: Exception) {
                EstadoVinculacion.Error(OTRO)
            }
        }
    }

    companion object {
        const val NO_DISPONIBLE = "Esta versión de BalooTV no trae SIMKL."
        const val OTRO = "No se ha podido vincular SIMKL. Inténtalo otra vez."
        private const val INTERVALO_S = 5
    }
}
