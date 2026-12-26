package app.balootv.movil.ui.ajustes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.balootv.movil.dominio.Servicio
import app.balootv.movil.simkl.CuentaVinculada
import app.balootv.movil.simkl.Vinculaciones
import app.balootv.movil.trakt.EstadoVinculacion
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Vincular SIMKL, como [TraktVinculacionViewModel]: la espera vive en [Vinculaciones]. */
@HiltViewModel
class SimklVinculacionViewModel @Inject constructor(
    private val vinculaciones: Vinculaciones,
    cuenta: CuentaVinculada,
) : ViewModel() {

    val estado: StateFlow<EstadoVinculacion> = vinculaciones.estadoSimkl

    /** Trakt vinculado ahora: la pantalla avisa de que se desvinculará. */
    val otroVinculado: StateFlow<Boolean> = cuenta.servicio.map { it == Servicio.TRAKT }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        vinculaciones.abrirSimkl()
    }

    /**
     * La pantalla vuelve a verse. En la tablet pudo quedarse guardada en su pestaña mientras se cancelaba la espera
     * (al vincular el otro servicio): sin código ni petición en marcha, pide uno.
     */
    fun alVolver() {
        if (estado.value == EstadoVinculacion.Inactiva) vinculaciones.abrirSimkl()
    }

    fun otroCodigo() = vinculaciones.otroCodigoSimkl()
}
