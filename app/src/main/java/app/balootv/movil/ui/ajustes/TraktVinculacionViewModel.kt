package app.balootv.movil.ui.ajustes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import app.balootv.movil.BuildConfig
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.trakt.AlmacenSesion
import app.balootv.movil.trakt.AvisoVinculacion
import app.balootv.movil.trakt.ColaEscrituras
import app.balootv.movil.trakt.ProgramadorSubida
import app.balootv.movil.trakt.EstadoVinculacion
import app.balootv.movil.trakt.TraktOauthApi
import app.balootv.movil.trakt.Vinculacion
import app.balootv.movil.dominio.Servicio
import app.balootv.movil.simkl.CuentaVinculada
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * La vinculación vive lo que la pantalla: sobrevive al giro y al paso por trakt.tv en Custom Tabs, y el sondeo se
 * para al salir (`viewModelScope`). Pide el código al abrirse.
 */
@HiltViewModel
class TraktVinculacionViewModel @Inject constructor(
    oauth: TraktOauthApi,
    almacen: AlmacenSesion,
    reloj: Reloj,
    cola: ColaEscrituras,
    subida: ProgramadorSubida,
    aviso: AvisoVinculacion,
    cuenta: CuentaVinculada,
) : ViewModel() {

    private val vinculacion = Vinculacion(oauth, almacen, reloj, BuildConfig.TRAKT_CLIENT_ID, viewModelScope) { usuario ->
        // Uno a la vez: SIMKL, si estaba, se desvincula en este aparato.
        cuenta.traktVinculado()
        aviso.anotar(cola.olvidarOtrasCuentas(usuario, Servicio.TRAKT))
        subida.programar()
    }

    val estado: StateFlow<EstadoVinculacion> = vinculacion.estado

    /** SIMKL vinculado ahora: la pantalla avisa de que se desvinculará. */
    val otroVinculado: StateFlow<Boolean> = cuenta.servicio.map { it == Servicio.SIMKL }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        vinculacion.empezar()
    }

    fun otroCodigo() = vinculacion.empezar()
}
