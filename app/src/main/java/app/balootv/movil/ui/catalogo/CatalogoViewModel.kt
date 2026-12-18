package app.balootv.movil.ui.catalogo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.balootv.cerebro.catalogo.Catalogo
import app.balootv.cerebro.catalogo.ConfigCatalogo
import app.balootv.cerebro.catalogo.FuenteAnime
import app.balootv.cerebro.catalogo.FuenteMasVisto
import app.balootv.cerebro.catalogo.FuenteTmdb
import app.balootv.cerebro.catalogo.OpcionesCatalogo
import app.balootv.cerebro.catalogo.Plataforma
import app.balootv.cerebro.catalogo.Portada
import app.balootv.cerebro.catalogo.TituloEnFila
import app.balootv.movil.preferencias.AlmacenPreferencias
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Una fila del catálogo en pantalla: lo que ha llegado y si viene más. */
data class FilaCatalogo(
    val id: String,
    val titulo: String,
    val titulos: List<TituloEnFila> = emptyList(),
    val hayMas: Boolean = true,
    val siguiente: Int = 0,
    val cargando: Boolean = true,
)

/** [plataforma] null: todas. [fallo]: TMDB no ha dado ninguna fila. */
data class EstadoCatalogo(
    val portada: Portada = Portada.PELICULAS,
    val plataforma: Plataforma? = null,
    val filas: List<FilaCatalogo> = emptyList(),
    val fallo: Boolean = false,
) {
    /** El anime se pide sin plataformas: no tiene sentido filtrarlo por ellas. */
    val ofreceFiltro: Boolean get() = portada != Portada.ANIME
}

/**
 * La pestaña Catálogo: Películas, Series y Anime con las filas de la tele (de `:cerebro`), filtrables por plataforma
 * (con una elegida no sale «Lo más visto del mes»).
 * Las opciones del modo avanzado se leen de Ajustes; si cambian, las filas se piden de nuevo. Una página siguiente que
 * falla deja la fila como estaba y se vuelve a pedir al acercarse otra vez al final (`PaginaTitulos.fallida`).
 */
@HiltViewModel
class CatalogoViewModel @Inject constructor(
    fuente: FuenteTmdb,
    masVisto: FuenteMasVisto,
    anime: FuenteAnime,
    almacen: AlmacenPreferencias,
) : ViewModel() {

    private var opciones = OpcionesCatalogo()
    private val catalogo = Catalogo(fuente, opciones = { opciones }, masVisto = masVisto, anime = anime)

    private val _estado = MutableStateFlow(EstadoCatalogo())
    val estado: StateFlow<EstadoCatalogo> = _estado.asStateFlow()

    val plataformas: List<Plataforma> get() = ConfigCatalogo.plataformas

    private var carga: Job? = null
    /** Sube con cada carga: una página siguiente pedida antes (con otra plataforma) no se pega a las filas nuevas. */
    private var generacion = 0

    init {
        viewModelScope.launch {
            almacen.preferencias.map { it.opcionesCatalogo() }.distinctUntilChanged().collect {
                opciones = it
                cargar()
            }
        }
    }

    fun elegirPortada(p: Portada) {
        if (p == _estado.value.portada) return
        // La plataforma no vale para el anime; al volver a Películas o Series, todas.
        _estado.update { it.copy(portada = p, plataforma = null) }
        cargar()
    }

    fun elegirPlataforma(p: Plataforma?) {
        if (p == _estado.value.plataforma) return
        _estado.update { it.copy(plataforma = p) }
        cargar()
    }

    fun reintentar() = cargar()

    private fun cargar() {
        carga?.cancel()
        generacion++
        val e = _estado.value
        val filas = catalogo.filas(e.portada, conPlataforma = e.plataforma != null).map { FilaCatalogo(it.id, it.titulo) }
        _estado.update { it.copy(filas = filas, fallo = false) }
        carga = viewModelScope.launch {
            val plataforma = e.plataforma?.id
            val paginas = filas.map { f -> async { runCatching { catalogo.fila(f.id, 0, plataforma) }.getOrNull() } }.awaitAll()
            val llenas = filas.zip(paginas).map { (f, p) ->
                f.copy(titulos = p?.titulos.orEmpty(), hayMas = p?.hayMas == true, siguiente = p?.siguiente ?: 0, cargando = false)
            }
            _estado.update { it.copy(filas = llenas, fallo = llenas.all { f -> f.titulos.isEmpty() }) }
        }
    }

    /** La página siguiente de una fila, al acercarse a su final. */
    fun mas(id: String) {
        val f = _estado.value.filas.firstOrNull { it.id == id }?.takeIf { it.hayMas && !it.cargando } ?: return
        cambiar(id) { it.copy(cargando = true) }
        val plataforma = _estado.value.plataforma?.id
        val g = generacion
        viewModelScope.launch {
            val p = runCatching { catalogo.fila(id, f.siguiente, plataforma) }.getOrNull()
            if (g != generacion) return@launch
            cambiar(id) {
                val nuevos = (it.titulos + p?.titulos.orEmpty()).distinctBy { t -> t.titulo.tmdbId }
                it.copy(titulos = nuevos, hayMas = p?.hayMas == true, siguiente = p?.siguiente ?: it.siguiente, cargando = false)
            }
        }
    }

    private fun cambiar(id: String, f: (FilaCatalogo) -> FilaCatalogo) =
        _estado.update { e -> e.copy(filas = e.filas.map { if (it.id == id) f(it) else it }) }
}
