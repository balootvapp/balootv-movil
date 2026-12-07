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
import kotlinx.coroutines.flow.StateFlow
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
) : ViewModel() {

    private val vinculacion = Vinculacion(oauth, almacen, reloj, BuildConfig.TRAKT_CLIENT_ID, viewModelScope) { usuario ->
        aviso.anotar(cola.olvidarOtrasCuentas(usuario))
        subida.programar()
    }

    val estado: StateFlow<EstadoVinculacion> = vinculacion.estado

    init {
        vinculacion.empezar()
    }

    fun otroCodigo() = vinculacion.empezar()
}
