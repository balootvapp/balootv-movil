package app.balootv.movil.ui.catalogo

import app.balootv.cerebro.idioma.RegionEnUso
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.balootv.cerebro.catalogo.Catalogo
import app.balootv.cerebro.catalogo.ConfigCatalogo
import app.balootv.cerebro.catalogo.EsperaVistos
import app.balootv.cerebro.catalogo.FotoVistos
import app.balootv.cerebro.catalogo.TipoFila
import app.balootv.movil.dominio.EnTuLista
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.trakt.RepositorioVistos
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withTimeoutOrNull
import app.balootv.cerebro.catalogo.FuenteAnime
import app.balootv.cerebro.catalogo.FuenteMasVisto
import app.balootv.cerebro.catalogo.FuenteTmdb
import app.balootv.cerebro.catalogo.MasVistoPlataformas
import app.balootv.cerebro.catalogo.OpcionesCatalogo
import app.balootv.cerebro.catalogo.Plataforma
import app.balootv.cerebro.catalogo.Portada
import app.balootv.cerebro.catalogo.QuitarLoVisto
import kotlinx.coroutines.flow.combine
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
    val titulos: List<TituloEnFila> = emptyList(),
    val hayMas: Boolean = true,
    val siguiente: Int = 0,
    val cargando: Boolean = true,
) {
    val titulo: String get() = ConfigCatalogo.fila(id)?.titulo ?: id
}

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
 * La pestaña Catálogo: Películas, Series y Anime con las filas de `:cerebro`, en el orden elegido en Ajustes y
 * filtrables por plataforma (con una elegida, «Lo más visto del mes» es lo de esa plataforma).
 * Las opciones del catálogo (Ajustes › Catálogo y Configuración avanzada) se leen de Ajustes; si cambian, o cambia la región, las filas se piden de nuevo. Una página siguiente que
 * falla deja la fila como estaba y se vuelve a pedir al acercarse otra vez al final (`PaginaTitulos.fallida`).
 * Con «Ocultar lo ya visto», las filas llegan sin lo visto de la cuenta; si al arrancar lo visto llega después que las
 * filas, se cargan otra vez, una sola y sin que se note, mientras nadie haya movido nada ([haMovido]).
 */
@HiltViewModel
class CatalogoViewModel @Inject constructor(
    fuente: FuenteTmdb,
    masVisto: FuenteMasVisto,
    anime: FuenteAnime,
    almacen: AlmacenPreferencias,
    vistos: RepositorioVistos,
    porPlataforma: MasVistoPlataformas,
) : ViewModel() {

    private var opciones = OpcionesCatalogo()

    /** Las claves de lo visto de ahora; null hasta que se lee lo guardado. */
    private val vistas: StateFlow<Set<String>?> = vistos.claves.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val fotos = FotoVistos(::clave)
    private val catalogo = Catalogo(
        fuente, opciones = { opciones }, masVisto = masVisto, anime = anime, vistos = { fotos.de(vistas.value.orEmpty()) }, porPlataforma = porPlataforma,
    )

    /** Las filas como llegaron; las que se pintan son las de [estado]. */
    private val _estado = MutableStateFlow(EstadoCatalogo())

    /**
     * Lo marcado como visto en el móvil con el catálogo ya cargado (en la ficha o con la pulsación larga): con «Ocultar
     * lo ya visto», sus carteles dejan de pintarse sin cargar nada, y vuelven si se desmarca. Como en la app de Android TV.
     */
    private val recienVistas = MutableStateFlow<Set<String>>(emptySet())

    val estado: StateFlow<EstadoCatalogo> = combine(_estado, recienVistas) { e, v -> if (opciones.ocultarVistos) e.sin(v) else e }
        .stateIn(viewModelScope, SharingStarted.Eagerly, EstadoCatalogo())

    val plataformas: List<Plataforma> get() = ConfigCatalogo.plataformas(RegionEnUso.actual)

    private var carga: Job? = null
    /** Sube con cada carga: una página siguiente pedida antes (con otra plataforma) no se pega a las filas nuevas. */
    private var generacion = 0

    /** El repaso del arranque: se hace una vez y nunca después de que alguien mueva o elija algo. */
    private var repasada = false
    private var movido = false
    private var espera: Job? = null
    /** Con una plataforma recién elegida y su lista de lo más visto aún haciéndose: al acabar, la fila se completa. */
    private var completar: Job? = null

    init {
        viewModelScope.launch { vistos.recienMarcadas.collect { cambios -> recienVistas.update { QuitarLoVisto.conCambios(it, cambios) } } }
        viewModelScope.launch {
            var primera = true
            var antes = RegionEnUso.actual
            combine(almacen.preferencias.map { it.opcionesCatalogo() }.distinctUntilChanged(), RegionEnUso.flujo, ::Pair).collect { (elegidas, region) ->
                opciones = elegidas
                // En otra región las plataformas y las filas son otras: se empieza por todas.
                if (region != antes) _estado.update { it.copy(plataforma = null) }
                antes = region
                if (!primera) repasada = true
                primera = false
                cargar()
            }
        }
    }

    /** La persona ha bajado por las filas o ha recorrido una: ya no se le cambia nada debajo. */
    fun haMovido() {
        movido = true
    }

    fun elegirPortada(p: Portada) {
        if (p == _estado.value.portada) return
        repasada = true
        // La plataforma no vale para el anime; al volver a Películas o Series, todas.
        _estado.update { it.copy(portada = p, plataforma = null) }
        cargar()
    }

    fun elegirPlataforma(p: Plataforma?) {
        if (p == _estado.value.plataforma) return
        repasada = true
        _estado.update { it.copy(plataforma = p) }
        cargar()
    }

    fun reintentar() {
        repasada = true
        cargar()
    }

    /** [repaso]: la carga del arranque repetida con lo visto ya llegado; las filas de ahora se quedan hasta tener las nuevas. */
    private fun cargar(repaso: Boolean = false) {
        carga?.cancel()
        espera?.cancel()
        if (!repaso) completar?.cancel()
        generacion++
        val e = _estado.value
        val filas = catalogo.filas(e.portada, conPlataforma = e.plataforma != null).map { FilaCatalogo(it.id) }
        if (!repaso) {
            // Una carga nueva ya trae o no lo visto según el ajuste: lo quitado a mano no se arrastra.
            recienVistas.value = emptySet()
            _estado.update { it.copy(filas = filas, fallo = false) }
        }
        carga = viewModelScope.launch {
            val plataforma = e.plataforma?.id
            // La primera vez, la lista de lo más visto de la plataforma puede no estar entera: se guarda su trabajo.
            val lista = if (plataforma != null && !repaso) runCatching { catalogo.prepararMasVisto(e.portada, conPlataforma = true) }.getOrNull() else null
            // Lo guardado de lo visto se lee en un momento: las filas lo esperan para no salir dos veces.
            if (opciones.ocultarVistos) withTimeoutOrNull(ESPERA_GUARDADO_MS) { vistas.first { it != null } }
            val paginas = filas.map { f -> async { runCatching { catalogo.fila(f.id, 0, plataforma) }.getOrNull() } }.awaitAll()
            val llenas = filas.zip(paginas).map { (f, p) ->
                f.copy(titulos = p?.titulos.orEmpty(), hayMas = p?.hayMas == true, siguiente = p?.siguiente ?: 0, cargando = false)
            }
            if (repaso && (movido || llenas.all { f -> f.titulos.isEmpty() })) return@launch
            _estado.update { it.copy(filas = llenas, fallo = llenas.all { f -> f.titulos.isEmpty() }) }
            if (!repaso) repasarVistos(llenas)
            // Con las filas ya puestas, la lista larga de lo más visto por plataforma se va haciendo por detrás (solo
            // para quien filtra por plataforma). Con una elegida, si la lista seguía a medias, al acabar se completa.
            if (e.plataforma == null) runCatching { catalogo.prepararMasVisto(e.portada) }
            else if (lista?.isActive == true) completar = viewModelScope.launch {
                lista.join()
                if (!movido) cargar(repaso = true)
            }
        }
    }

    /** Si las filas se cargaron antes de que llegara lo visto de la cuenta, se cargan otra vez: una sola, y sin mover a nadie. */
    private fun repasarVistos(puestas: List<FilaCatalogo>) {
        if (!opciones.ocultarVistos) repasada = true
        if (repasada || movido) return
        espera = viewModelScope.launch {
            val llegaron = EsperaVistos.enFilas(vistas.filterNotNull()) { v ->
                puestas.any { f -> f.titulos.any { clave(it.titulo.tipo, it.titulo.tmdbId) in v } }
            }
            repasada = true
            if (llegaron && !movido) cargar(repaso = true)
        }
    }

    /** La página siguiente de una fila, al acercarse a su final. */
    fun mas(id: String) {
        val f = _estado.value.filas.firstOrNull { it.id == id }?.takeIf { it.hayMas && !it.cargando } ?: return
        if (f.titulos.isNotEmpty()) movido = true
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

    /** Sin los carteles de [vistas]; los de su derecha ocupan el sitio y nada se carga de nuevo. */
    private fun EstadoCatalogo.sin(vistas: Set<String>): EstadoCatalogo {
        if (vistas.isEmpty()) return this
        val nuevas = filas.map { f ->
            val quedan = QuitarLoVisto.sin(f.titulos, vistas) { listOf(clave(it.titulo.tipo, it.titulo.tmdbId)) }
            if (quedan === f.titulos) f else f.copy(titulos = quedan)
        }
        return copy(filas = nuevas)
    }

    private companion object {
        const val ESPERA_GUARDADO_MS = 2_000L

        /** La clave de lo visto de un título del catálogo, la de `RepositorioVistos.claves`. */
        fun clave(tipo: TipoFila, tmdbId: Int): String = EnTuLista.clave(if (tipo == TipoFila.SERIE) Tipo.SERIE else Tipo.PELICULA, tmdbId)
    }
}
