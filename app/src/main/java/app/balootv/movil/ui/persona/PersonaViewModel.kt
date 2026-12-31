package app.balootv.movil.ui.persona

import app.balootv.cerebro.idioma.RegionEnUso
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.Job
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import app.balootv.movil.dominio.PapelFicha
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.tmdb.RepositorioPersonas
import app.balootv.movil.ui.Ruta
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface EstadoPersona {
    data object Cargando : EstadoPersona

    /** Sus películas y series, de más a menos conocidas; vacía si TMDB no tiene ninguna con cartel. */
    data class Datos(val obras: List<Titulo>) : EstadoPersona

    /** TMDB no ha contestado (sin red). */
    data object Error : EstadoPersona
}

/**
 * La pantalla de una persona de «Dirección y reparto»: su filmografía se pide al abrirla, nunca antes.
 */
@HiltViewModel
class PersonaViewModel(
    private val id: Int,
    private val papel: PapelFicha,
    private val personas: RepositorioPersonas,
) : ViewModel() {

    @Inject constructor(guardado: SavedStateHandle, personas: RepositorioPersonas) : this(
        guardado.toRoute<Ruta.Persona>().id,
        guardado.toRoute<Ruta.Persona>().let { r -> PapelFicha.entries.firstOrNull { it.name == r.papel } ?: PapelFicha.REPARTO },
        personas,
    )

    private val _estado = MutableStateFlow<EstadoPersona>(EstadoPersona.Cargando)
    val estado: StateFlow<EstadoPersona> = _estado.asStateFlow()

    private var carga: Job? = null

    init {
        cargar()
        viewModelScope.launch { RegionEnUso.flujo.drop(1).collect { reintentar() } }
    }

    fun reintentar() {
        _estado.value = EstadoPersona.Cargando
        cargar()
    }

    private fun cargar() {
        carga?.cancel()
        carga = viewModelScope.launch {
            _estado.value = personas.filmografia(id, papel)?.let(EstadoPersona::Datos) ?: EstadoPersona.Error
        }
    }
}
