package app.balootv.movil.ui.ficha

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import app.balootv.movil.descargas.Descarga
import app.balootv.movil.descargas.RepositorioDescargas
import app.balootv.movil.dominio.EpisodioTele
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.reproductor.Reproducir
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Las descargas vistas desde la ficha: cuál de este título está bajada o bajando, y pedir más. */
@HiltViewModel
class DescargasFichaViewModel @Inject constructor(private val repo: RepositorioDescargas) : ViewModel() {

    /** Por clave de la petición (`PeticionReproduccion.clave`). */
    val descargas: StateFlow<Map<String, Descarga>> = repo.descargas
        .map { l -> l.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun descargar(titulo: Titulo, episodio: EpisodioTele?) {
        val p = Reproducir.peticion(titulo, episodio) ?: return
        viewModelScope.launch { repo.pedir(p, titulo.titulo, titulo.cartel) }
    }

    /** Toda la temporada, en orden: lo que ya estaba se queda como estaba. */
    fun descargarTemporada(titulo: Titulo, episodios: List<EpisodioTele>) {
        viewModelScope.launch {
            episodios.forEach { e -> Reproducir.peticion(titulo, e)?.let { repo.pedir(it, titulo.titulo, titulo.cartel) } }
        }
    }
}
