package app.balootv.movil.ui.descargas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import dagger.hilt.android.lifecycle.HiltViewModel
import app.balootv.cerebro.MotorFuentes
import app.balootv.cerebro.fuentes.Puntuado
import app.balootv.movil.descargas.Descarga
import app.balootv.movil.descargas.RepositorioDescargas
import app.balootv.movil.reproductor.CapacidadesAparato
import app.balootv.movil.tmdb.DatosFuentes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.balootv.movil.reproductor.ClaveServicio
import javax.inject.Inject

/** Lo que ocupa lo descargado y lo que queda libre en el móvil. */
data class Espacio(val ocupado: Long, val libre: Long)

/** «Cambiar enlace» de una descarga: buscando, la lista (con tamaños) o por qué no salió. */
sealed interface FuentesDescarga {
    data object Cerrado : FuentesDescarga
    data class Buscando(val id: String) : FuentesDescarga
    data class Lista(val id: String, val fuentes: List<Puntuado>) : FuentesDescarga
    data class Fallo(val id: String, val causa: Escrito) : FuentesDescarga
}

@HiltViewModel
class DescargasViewModel @Inject constructor(
    private val repo: RepositorioDescargas,
    private val motor: MotorFuentes,
    private val datosFuentes: DatosFuentes,
    private val clave: ClaveServicio,
) : ViewModel() {

    /** El nombre del servicio en uso, para «En TorBox» / «Aún no está en Premiumize». */
    val servicio: String get() = clave.actual().servicio.nombre

    /** null mientras se lee la base la primera vez. */
    val descargas: StateFlow<List<Descarga>?> =
        repo.descargas.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val espacio: StateFlow<Espacio?> = repo.descargas
        .map { withContext(Dispatchers.IO) { Espacio(repo.ocupado(), repo.libre()) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _fuentes = MutableStateFlow<FuentesDescarga>(FuentesDescarga.Cerrado)
    val fuentes: StateFlow<FuentesDescarga> = _fuentes.asStateFlow()

    init {
        viewModelScope.launch { repo.seguirSiHace() }
    }

    fun pausar(d: Descarga) = viewModelScope.launch { repo.pausar(d.id) }
    fun reanudar(d: Descarga) = viewModelScope.launch { repo.reanudar(d.id) }
    fun borrar(d: Descarga) = viewModelScope.launch { repo.borrar(d.id) }

    /** Busca las fuentes de [d] como Reproducir, pero sin quitar el 4K: aquí se elige viendo el tamaño. En el idioma en que se pidió. */
    fun buscarFuentes(d: Descarga) {
        _fuentes.value = FuentesDescarga.Buscando(d.id)
        viewModelScope.launch {
            val pref = CapacidadesAparato.preferencias().con(d.peticion.idiomasPedidos)
            val h = runCatching { motor.buscar(datosFuentes.busqueda(d.peticion, pref.contenido), pref) }.getOrNull()
            val lista = h?.eleccion?.lista.orEmpty()
            if (_fuentes.value != FuentesDescarga.Buscando(d.id)) return@launch
            _fuentes.value = if (lista.isEmpty()) {
                FuentesDescarga.Fallo(d.id, if (h == null) Escrito { Frases.descargas.sinConexionPruebaLuego } else Escrito { Frases.descargas.noHayMasEnlaces })
            } else {
                FuentesDescarga.Lista(d.id, lista)
            }
        }
    }

    fun elegirFuente(id: String, f: Puntuado) {
        _fuentes.value = FuentesDescarga.Cerrado
        val url = f.candidato.enlace?.url ?: return
        viewModelScope.launch { repo.cambiarFuente(id, url, f.linea, f.candidato.enlace?.videoSize) }
    }

    fun cerrarFuentes() {
        _fuentes.value = FuentesDescarga.Cerrado
    }
}
