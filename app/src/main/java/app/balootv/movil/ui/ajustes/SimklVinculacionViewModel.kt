package app.balootv.movil.ui.ajustes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.balootv.cerebro.simkl.ClienteSimkl
import app.balootv.cerebro.simkl.ConfigSimkl
import app.balootv.cerebro.simkl.VinculoSimkl
import app.balootv.movil.dominio.Servicio
import app.balootv.movil.simkl.CuentaVinculada
import app.balootv.movil.simkl.VinculacionSimkl
import app.balootv.movil.trakt.AvisoVinculacion
import app.balootv.movil.trakt.ColaEscrituras
import app.balootv.movil.trakt.EstadoVinculacion
import app.balootv.movil.trakt.ProgramadorSubida
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Vincular SIMKL, como [TraktVinculacionViewModel]: vive lo que la pantalla y pide el código al abrirse. Al aprobarse,
 * Trakt (si estaba) se desvincula en este aparato, lo encolado con otra cuenta de SIMKL se descarta y lo demás se sube.
 */
@HiltViewModel
class SimklVinculacionViewModel @Inject constructor(
    config: ConfigSimkl,
    cliente: ClienteSimkl,
    cuenta: CuentaVinculada,
    cola: ColaEscrituras,
    subida: ProgramadorSubida,
    aviso: AvisoVinculacion,
) : ViewModel() {

    private val vinculo = VinculoSimkl(cliente)

    private val vinculacion = VinculacionSimkl(config.disponible, vinculo::vincular, viewModelScope) { sesion ->
        cuenta.vincularSimkl(sesion)
        sesion.cuenta?.let { aviso.anotar(cola.olvidarOtrasCuentas(it, Servicio.SIMKL)) }
        subida.programar()
    }

    val estado: StateFlow<EstadoVinculacion> = vinculacion.estado

    /** Trakt vinculado ahora: la pantalla avisa de que se desvinculará. */
    val otroVinculado: StateFlow<Boolean> = cuenta.servicio.map { it == Servicio.TRAKT }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        vinculacion.empezar()
    }

    fun otroCodigo() = vinculacion.empezar()
}
