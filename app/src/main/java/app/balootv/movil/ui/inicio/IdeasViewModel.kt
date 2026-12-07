package app.balootv.movil.ui.inicio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import app.balootv.movil.EstadoForzado
import app.balootv.movil.dominio.ClaseFila
import app.balootv.movil.dominio.Episodio
import app.balootv.movil.dominio.FilaIdeas
import app.balootv.movil.episodios.RepositorioEpisodios
import kotlinx.coroutines.flow.update
import app.balootv.movil.dominio.FiltroIdeas
import app.balootv.movil.dominio.SinConexion
import app.balootv.movil.trakt.AlmacenSesion
import app.balootv.movil.trakt.IdeasGuardadas
import app.balootv.movil.trakt.RepositorioIdeas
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
import java.time.Instant
import javax.inject.Inject

sealed interface EstadoIdeas {
    data object SinTrakt : EstadoIdeas
    data object SesionCaducada : EstadoIdeas
    data object Cargando : EstadoIdeas

    /**
     * Las filas guardadas con el filtro elegido; [sinConexionDesde], cuándo se pidieron si el último intento se quedó
     * sin red; [aviso], la causa si falló por otra cosa.
     */
    data class Datos(val filas: List<FilaIdeas>, val sinConexionDesde: Instant? = null, val aviso: String? = null) : EstadoIdeas

    /** Lo guardado no deja ninguna fila de 4. */
    data object Vacio : EstadoIdeas

    /** No hay nada guardado y el refresco falló. */
    data class Error(val mensaje: String) : EstadoIdeas
}

/**
 * Las filas de recomendaciones del Inicio (lo que fue la pestaña Ideas): lee Room (`RepositorioIdeas.ideas`) y, al
 * abrir Inicio o al vincular, pide a Trakt solo si lo guardado es de otro día de Madrid. Sin red enseña lo guardado;
 * sin nada guardado, el error.
 */
@HiltViewModel
class IdeasViewModel @Inject constructor(
    private val repo: RepositorioIdeas,
    private val episodios: RepositorioEpisodios,
    almacen: AlmacenSesion,
    estadoForzado: EstadoForzado,
) : ViewModel() {

    private val forzado = estadoForzado.valor
    private val fallo = MutableStateFlow<Throwable?>(null)
    private var refresco: Job? = null
    private val _temporadasEnLaTele = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val preguntadas = mutableSetOf<String>()

    /**
     * De la fila de temporada nueva, por `Titulo.clave`, la temporada como la numera la tele (su episodio 1 por
     * `enLaTele`); mientras no se sabe, la pantalla enseña la de TMDB.
     */
    val temporadasEnLaTele: StateFlow<Map<String, Int>> = _temporadasEnLaTele.asStateFlow()

    val estado: StateFlow<EstadoIdeas> = when (forzado) {
        "sintrakt" -> flowOf(EstadoIdeas.SinTrakt)
        "cargando" -> flowOf(EstadoIdeas.Cargando)
        "vacio" -> flowOf(EstadoIdeas.Vacio)
        "error" -> flowOf(EstadoIdeas.Error(ERROR_FORZADO))
        "demo" -> flowOf(EstadoIdeas.Datos(DemoInicio.ideas))
        // Sin red y sin nada a medias: con lo guardado hace 2 h, o sin nada guardado.
        "sinred" -> flowOf(EstadoIdeas.Datos(DemoInicio.ideas, sinConexionDesde = Instant.now().minusSeconds(7_200)))
        "sinredvacio" -> flowOf(EstadoIdeas.Error(mensaje(SinConexion())))
        // Películas y series juntas, como el Inicio de la tele y de Windows.
        else -> combine(almacen.sesion, almacen.caducada, repo.ideas(FiltroIdeas.Todo), fallo) { sesion, caducada, ideas, error ->
            when {
                sesion == null -> EstadoIdeas.SinTrakt
                caducada -> EstadoIdeas.SesionCaducada
                else -> estadoDe(ideas, error)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoIdeas.Cargando)

    init {
        if (forzado == null) {
            viewModelScope.launch {
                combine(almacen.sesion, almacen.caducada) { sesion, caducada -> sesion != null && !caducada }
                    .distinctUntilChanged()
                    .filter { it }
                    .collect { refrescar() }
            }
            viewModelScope.launch { estado.collect { (it as? EstadoIdeas.Datos)?.let(::numerarTemporadas) } }
        }
    }

    private fun numerarTemporadas(datos: EstadoIdeas.Datos) {
        val fila = datos.filas.firstOrNull { it.clase is ClaseFila.TemporadaNueva } ?: return
        val temporadas = (fila.clase as ClaseFila.TemporadaNueva).temporadas
        fila.titulos.forEach { serie ->
            val temporada = temporadas[serie.clave] ?: return@forEach
            if (!preguntadas.add("${serie.clave}:$temporada")) return@forEach
            viewModelScope.launch {
                val enTele = episodios.enLaTele(serie, Episodio(temporada, 1, null, null)) ?: return@launch
                _temporadasEnLaTele.update { it + (serie.clave to enTele.temporada) }
            }
        }
    }

    /** Pide Ideas a Trakt si toca (otro día de Madrid o nada guardado); el resultado llega por Room. */
    fun refrescar() {
        if (refresco?.isActive == true) return
        refresco = viewModelScope.launch {
            try {
                repo.refrescarSiToca()
                fallo.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fallo.value = e
            }
        }
    }

    private fun estadoDe(ideas: IdeasGuardadas?, error: Throwable?): EstadoIdeas = when {
        ideas == null && error == null -> EstadoIdeas.Cargando
        ideas == null -> EstadoIdeas.Error(mensaje(error!!))
        ideas.filas.isEmpty() -> EstadoIdeas.Vacio
        else -> EstadoIdeas.Datos(
            ideas.filas,
            sinConexionDesde = ideas.guardado.actualizadoEn.takeIf { ideas.guardado.sinConexion },
            // Sin red ya lo dice la banda; otro fallo se avisa sin vaciar la pantalla.
            aviso = error?.takeIf { it !is SinConexion }?.let(::mensaje),
        )
    }

    private fun mensaje(error: Throwable): String = when (error) {
        is SinConexion -> "Sin conexión. Cuando vuelva la red, aquí tendrás ideas para esta noche."
        is HttpException -> "Trakt ha respondido con un error (${error.code()})."
        else -> "No se ha podido leer Trakt."
    }

    private companion object {
        const val ERROR_FORZADO = "Trakt ha respondido con un error (503)."
    }
}
