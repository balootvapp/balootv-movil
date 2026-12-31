package app.balootv.movil.ui.historial

import app.balootv.cerebro.idioma.RegionEnUso
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import dagger.hilt.android.lifecycle.HiltViewModel
import app.balootv.movil.EstadoForzado
import app.balootv.movil.dominio.EntradaHistorial
import app.balootv.movil.dominio.Episodio
import app.balootv.movil.episodios.RepositorioEpisodios
import kotlinx.coroutines.flow.update
import app.balootv.movil.dominio.FiltroIdeas
import app.balootv.movil.dominio.Historial
import app.balootv.movil.dominio.MesHistorial
import app.balootv.movil.dominio.SinConexion
import app.balootv.movil.historial.RepositorioHistorial
import app.balootv.movil.trakt.AlmacenSesion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.time.ZoneId
import javax.inject.Inject

sealed interface EstadoHistorial {
    data object SinTrakt : EstadoHistorial
    data object SesionCaducada : EstadoHistorial

    /** La primera descarga: aún no hay nada guardado. */
    data object Cargando : EstadoHistorial

    /** Los meses con el filtro y la búsqueda (vacío si nada coincide); [sinConexion] si el último intento no tuvo red. */
    data class Datos(val meses: List<MesHistorial>, val sinConexion: Boolean = false, val aviso: Escrito? = null) : EstadoHistorial

    /** Trakt no tiene nada visto. */
    data object Vacio : EstadoHistorial

    /** No hay nada guardado y la descarga falló. */
    data class Error(val escrito: Escrito) : EstadoHistorial {
        val mensaje: String get() = escrito.texto
    }
}

/**
 * Historial (desde «Lo último que has visto» de Inicio): lee Room con el filtro y la búsqueda y, al abrir o al
 * vincular, pide a Trakt lo nuevo. Sin red enseña lo guardado con la banda; sin nada guardado, el error.
 */
@HiltViewModel
class HistorialViewModel @Inject constructor(
    private val repo: RepositorioHistorial,
    private val episodios: RepositorioEpisodios,
    almacen: AlmacenSesion,
    estadoForzado: EstadoForzado,
) : ViewModel() {

    private val forzado = estadoForzado.valor
    private val _filtro = MutableStateFlow(FiltroIdeas.Todo)
    private val _busqueda = MutableStateFlow("")

    /** null mientras no ha terminado la primera petición; después, el fallo de la última (o ninguno). */
    private val resultado = MutableStateFlow<Resultado?>(null)
    private var actualizacion: Job? = null
    private val _enLaTele = MutableStateFlow<Map<Long, Episodio>>(emptyMap())
    private val preguntados = mutableSetOf<Long>()

    val filtro: StateFlow<FiltroIdeas> = _filtro.asStateFlow()

    /** El episodio de cada vez (por su id) como lo numera la tele; lo que no se sabe no está. */
    val enLaTele: StateFlow<Map<Long, Episodio>> = _enLaTele.asStateFlow()
    val busqueda: StateFlow<String> = _busqueda.asStateFlow()

    val estado: StateFlow<EstadoHistorial> = when (forzado) {
        "sintrakt" -> flowOf(EstadoHistorial.SinTrakt)
        "cargando" -> flowOf(EstadoHistorial.Cargando)
        "vacio" -> flowOf(EstadoHistorial.Vacio)
        "error" -> flowOf(EstadoHistorial.Error(mensaje(SinConexion())))
        else -> combine(
            combine(almacen.sesion, almacen.caducada) { sesion, caducada -> sesion to caducada },
            repo.entradas(),
            _filtro,
            _busqueda,
            resultado,
        ) { (sesion, caducada), entradas, filtro, busqueda, ultimo ->
            when {
                sesion == null -> EstadoHistorial.SinTrakt
                caducada -> EstadoHistorial.SesionCaducada
                else -> estadoDe(entradas, filtro, busqueda, ultimo)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoHistorial.Cargando)

    init {
        if (forzado == null) {
            viewModelScope.launch {
                combine(almacen.sesion, almacen.caducada) { sesion, caducada -> sesion != null && !caducada }
                    .distinctUntilChanged()
                    .filter { it }
                    .collect { actualizar() }
            }
        }
    }

    fun elegir(filtro: FiltroIdeas) {
        _filtro.value = filtro
    }

    fun buscar(texto: String) {
        _busqueda.value = texto
    }

    /** Pide a Trakt lo nuevo; el resultado llega por Room. También es el «Reintentar». */
    fun actualizar() {
        if (actualizacion?.isActive == true) return
        actualizacion = viewModelScope.launch {
            resultado.value = try {
                repo.actualizar()
                Resultado(null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Resultado(e)
            }
        }
    }

    /** «Marcar como no visto» de esa vez: sale al momento y se quita de Trakt por la cola. */
    fun quitar(id: Long) {
        viewModelScope.launch { repo.quitar(id) }
    }

    /**
     * Pregunta la numeración de la tele de los episodios que se enseñan (al pintarse su fila); cada vez una sola vez.
     * `RepositorioEpisodios` guarda cada serie en memoria, así que un maratón cuesta una petición.
     */
    fun numerar(entradas: List<EntradaHistorial>) {
        val nuevas = entradas.filter { it.episodio != null && preguntados.add(it.id) }
        if (nuevas.isEmpty()) return
        viewModelScope.launch {
            nuevas.forEach { entrada ->
                val enTele = episodios.enLaTele(entrada.titulo, entrada.episodio!!) ?: return@forEach
                _enLaTele.update { it + (entrada.id to enTele) }
            }
        }
    }

    private fun estadoDe(entradas: List<EntradaHistorial>, filtro: FiltroIdeas, busqueda: String, ultimo: Resultado?): EstadoHistorial {
        val fallo = ultimo?.fallo
        return when {
            entradas.isEmpty() && ultimo == null -> EstadoHistorial.Cargando
            entradas.isEmpty() && fallo != null -> EstadoHistorial.Error(mensaje(fallo))
            entradas.isEmpty() -> EstadoHistorial.Vacio
            else -> EstadoHistorial.Datos(
                Historial.agrupar(entradas, filtro, busqueda, ZONA),
                sinConexion = fallo is SinConexion,
                aviso = fallo?.takeIf { it !is SinConexion }?.let(::mensaje),
            )
        }
    }

    private fun mensaje(error: Throwable): Escrito = when (error) {
        is SinConexion -> Escrito { Frases.historial.sinRed }
        is HttpException -> Escrito { Frases.cuentas.haRespondidoConError("Trakt", error.code()) }
        else -> Escrito { Frases.cuentas.sinLeer("Trakt") }
    }

    private class Resultado(val fallo: Throwable?)

    private companion object {
        val ZONA: ZoneId get() = RegionEnUso.actual.zona
    }
}
