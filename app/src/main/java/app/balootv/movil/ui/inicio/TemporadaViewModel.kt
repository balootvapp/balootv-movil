package app.balootv.movil.ui.inicio

import app.balootv.cerebro.idioma.RegionEnUso
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.balootv.cerebro.catalogo.Catalogo
import app.balootv.cerebro.catalogo.FotoVistos
import app.balootv.cerebro.catalogo.FuenteTmdb
import app.balootv.cerebro.catalogo.OpcionesCatalogo
import app.balootv.cerebro.catalogo.PaginaTitulos
import app.balootv.cerebro.catalogo.QuitarLoVisto
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import app.balootv.cerebro.catalogo.TipoFila
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.dominio.ClaseFila
import app.balootv.movil.dominio.EnTuLista
import app.balootv.movil.dominio.FilaIdeas
import app.balootv.movil.dominio.Ids
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.preferencias.AlmacenPreferencias
import app.balootv.movil.trakt.RepositorioVistos
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/**
 * La fila de temporada del Inicio («Películas de Navidad»): la de Películas del catálogo, solo en sus fechas y si no se
 * ha escondido en Ajustes › Catálogo. Se pide un segundo después de abrir, para no competir con Seguir viendo, y otra
 * vez si cambian las opciones del catálogo o la región. Si no llega (sin red), se reintenta unas pocas veces y no se enseña nada.
 */
@HiltViewModel
class TemporadaViewModel(
    fuente: FuenteTmdb,
    almacen: AlmacenPreferencias,
    vistos: RepositorioVistos,
    hoy: () -> LocalDate,
) : ViewModel() {

    @Inject constructor(fuente: FuenteTmdb, almacen: AlmacenPreferencias, vistos: RepositorioVistos) : this(fuente, almacen, vistos, LocalDate::now)

    private var opciones = OpcionesCatalogo()
    private val vistas: StateFlow<Set<String>> = vistos.claves.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    private val fotos = FotoVistos { tipo, id -> EnTuLista.clave(if (tipo == TipoFila.SERIE) Tipo.SERIE else Tipo.PELICULA, id) }
    private val catalogo = Catalogo(fuente, hoy, opciones = { opciones }, vistos = { fotos.de(vistas.value) })

    /** La fila con el id de la del catálogo: su nombre se escribe al pintarla, en el idioma de ese momento. */
    private val _fila = MutableStateFlow<Pair<String, FilaIdeas>?>(null)

    /** Lo marcado como visto en el móvil con la fila ya puesta: con «Ocultar lo ya visto», su cartel deja de pintarse. */
    private val recienVistas = MutableStateFlow<Set<String>>(emptySet())

    /** null si hoy no toca ninguna, está escondida, todavía no ha llegado o se ha quedado sin carteles. */
    val fila: StateFlow<FilaIdeas?> = combine(_fila, recienVistas, Frases.enUso) { puesta, v, _ ->
        val f = puesta?.let { (id, fila) -> Catalogo.tituloDeTemporada(id)?.let { fila.copy(clase = ClaseFila.DeTemporada(it)) } ?: fila }
        if (f == null || !opciones.ocultarVistos) return@combine f
        val quedan = QuitarLoVisto.sin(f.titulos, v) { listOf(it.clave) }
        if (quedan === f.titulos) f else if (quedan.isEmpty()) null else f.copy(titulos = quedan)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        viewModelScope.launch { vistos.recienMarcadas.collect { cambios -> recienVistas.update { QuitarLoVisto.conCambios(it, cambios) } } }
        viewModelScope.launch {
            var antes = RegionEnUso.actual
            combine(almacen.preferencias.map { it.opcionesCatalogo() }.distinctUntilChanged(), RegionEnUso.flujo, ::Pair).collectLatest { (elegidas, region) ->
                opciones = elegidas
                if (region != antes) _fila.value = null
                antes = region
                delay(ESPERA_MS)
                repeat(REINTENTOS + 1) { intento ->
                    if (intento > 0) delay(ESPERA_REINTENTO_MS)
                    val p = runCatching { catalogo.deTemporada() }.getOrElse { PaginaTitulos("", "", false, emptyList(), false, 0, fallida = true) }
                    if (p == null || p.titulos.isNotEmpty()) {
                        // La fila nueva ya viene sin lo visto, si el ajuste lo pide.
                        recienVistas.value = emptySet()
                        _fila.value = p?.let { it.id to fila(it) }
                        return@collectLatest
                    }
                }
            }
        }
    }

    private fun fila(p: PaginaTitulos) = FilaIdeas(
        ClaseFila.DeTemporada(p.titulo),
        p.titulos.take(MAXIMO).map { e ->
            val t = e.titulo
            Titulo(
                tipo = Tipo.PELICULA, ids = Ids(t.tmdbId), titulo = t.nombre, anio = t.fecha?.take(4)?.toIntOrNull(),
                cartel = t.poster?.let { "${Catalogo.IMAGENES}/w342$it" }, fondo = t.fondo?.let { "${Catalogo.IMAGENES}/w780$it" },
                sinopsis = t.sinopsis, notaTmdb = t.nota?.toFloat(),
            )
        },
    )

    private companion object {
        const val ESPERA_MS = 1_000L
        const val REINTENTOS = 2
        const val ESPERA_REINTENTO_MS = 5_000L
        const val MAXIMO = 20
    }
}
