package app.balootv.movil.ui.buscar

import app.balootv.cerebro.idioma.RegionEnUso
import kotlinx.coroutines.flow.drop
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import dagger.hilt.android.lifecycle.HiltViewModel
import app.balootv.movil.EstadoForzado
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.tmdb.RepositorioTitulos
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface EstadoBuscar {
    /** Aún no se ha escrito nada. */
    data object Inicial : EstadoBuscar

    /** Esperando a TMDB, sin nada que enseñar mientras tanto. */
    data class Buscando(val texto: String) : EstadoBuscar

    data class Resultados(val texto: String, val titulos: List<Titulo>) : EstadoBuscar

    /** TMDB ha contestado sin nada. */
    data class SinResultados(val texto: String) : EstadoBuscar

    /** TMDB no ha contestado (sin red, casi siempre). */
    data class Error(val texto: String, val escrito: Escrito) : EstadoBuscar {
        val mensaje: String get() = escrito.texto
    }
}

/**
 * La pestaña Buscar: busca en TMDB 300 ms después de la última pulsación; el título elegido abre su ficha, donde se
 * reproduce, se descarga o se apunta. No hace falta Trakt. [texto] es lo escrito en el campo.
 */
@HiltViewModel
class BuscarViewModel @Inject constructor(
    private val titulos: RepositorioTitulos,
    estadoForzado: EstadoForzado,
) : ViewModel() {

    private val forzado = estadoForzado.valor

    private val _texto = MutableStateFlow(if (forzado == "cargando" || forzado == "error") EJEMPLO else "")
    val texto: StateFlow<String> = _texto.asStateFlow()

    private val _estado = MutableStateFlow(
        when (forzado) {
            "cargando" -> EstadoBuscar.Buscando(EJEMPLO)
            "error" -> EstadoBuscar.Error(EJEMPLO, ERROR)
            else -> EstadoBuscar.Inicial
        },
    )
    val estado: StateFlow<EstadoBuscar> = _estado.asStateFlow()

    private var busqueda: Job? = null

    init {
        // Lo buscado se vuelve a pedir en la región nueva, y lo que venía de la otra ya no llega.
        if (forzado == null) viewModelScope.launch { RegionEnUso.flujo.drop(1).collect { reintentar() } }
    }

    /** Lo escrito en el campo; la búsqueda sale 300 ms después de la última pulsación. En blanco, al principio. */
    fun buscar(texto: String) {
        _texto.value = texto
        busqueda?.cancel()
        if (texto.isBlank()) {
            _estado.value = EstadoBuscar.Inicial
            return
        }
        // Lo encontrado se queda mientras se escribe; si no había nada, los esqueletos.
        if (_estado.value !is EstadoBuscar.Resultados) _estado.value = EstadoBuscar.Buscando(texto.trim())
        busqueda = viewModelScope.launch {
            delay(ESPERA_MS)
            pedir(texto.trim())
        }
    }

    /** Vuelve a pedir lo escrito, sin esperar. */
    fun reintentar() {
        val texto = _texto.value.trim()
        if (texto.isEmpty()) return
        busqueda?.cancel()
        _estado.value = EstadoBuscar.Buscando(texto)
        busqueda = viewModelScope.launch { pedir(texto) }
    }

    private suspend fun pedir(texto: String) {
        // Sin una letra ni un número no hay título que buscar (y TMDB puede contestar con un fallo que no es de la red).
        if (texto.none { it.isLetterOrDigit() }) {
            _estado.value = EstadoBuscar.SinResultados(texto)
            return
        }
        val encontrados = titulos.buscar(texto)
        _estado.value = when {
            encontrados == null -> EstadoBuscar.Error(texto, ERROR)
            encontrados.isEmpty() -> EstadoBuscar.SinResultados(texto)
            else -> EstadoBuscar.Resultados(texto, encontrados)
        }
    }

    private companion object {
        const val ESPERA_MS = 300L
        const val EJEMPLO = "adolescencia"
        val ERROR = Escrito { Frases.buscar.sinBuscar }
    }
}
