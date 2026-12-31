package app.balootv.movil.ui.inicio

import kotlinx.coroutines.cancelAndJoin
import app.balootv.cerebro.idioma.RegionEnUso
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import dagger.hilt.android.lifecycle.HiltViewModel
import app.balootv.movil.EstadoForzado
import app.balootv.movil.dominio.ClaseFila
import app.balootv.movil.dominio.Episodio
import app.balootv.movil.dominio.FilaIdeas
import app.balootv.movil.episodios.RepositorioEpisodios
import kotlinx.coroutines.flow.update
import app.balootv.movil.dominio.FiltroIdeas
import app.balootv.movil.dominio.SinConexion
import app.balootv.movil.trakt.EstadoCuenta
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
    data class Datos(val filas: List<FilaIdeas>, val sinConexionDesde: Instant? = null, val aviso: Escrito? = null) : EstadoIdeas

    /** Lo guardado no deja ninguna fila de 4. */
    data object Vacio : EstadoIdeas

    /** No hay nada guardado y el refresco falló. */
    data class Error(val escrito: Escrito) : EstadoIdeas {
        val mensaje: String get() = escrito.texto
    }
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
    almacen: EstadoCuenta,
    estadoForzado: EstadoForzado,
) : ViewModel() {

    private val forzado = estadoForzado.valor
    private val fallo = MutableStateFlow<Throwable?>(null)
    private var refresco: Job? = null
    private var pendiente = false
    private val _temporadasEnLaTele = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val preguntadas = mutableSetOf<String>()

    /**
     * De la fila de temporada nueva, por `Titulo.clave`, la temporada como la numera la tele (su episodio 1 por
     * `deTmdb`); mientras no se sabe, la pantalla enseña la de TMDB.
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
        else -> combine(almacen.servicio, almacen.caducada, repo.ideas(FiltroIdeas.Todo), fallo) { servicio, caducada, ideas, error ->
            when {
                servicio == null -> EstadoIdeas.SinTrakt
                caducada -> EstadoIdeas.SesionCaducada
                else -> estadoDe(ideas, error)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoIdeas.Cargando)

    init {
        if (forzado == null) {
            viewModelScope.launch {
                // Al vincular Trakt o SIMKL y, con SIMKL, cada vez que cambia lo visto en la cuenta (lo baja Inicio).
                // Y al cambiar de región, cada una con sus ideas guardadas.
                var antes = RegionEnUso.actual
                combine(almacen.servicio, almacen.caducada, repo.huellaVistos(), RegionEnUso.flujo) { servicio, caducada, huella, region ->
                    (if (servicio != null && !caducada) servicio to huella else null) to region
                }
                    .distinctUntilChanged()
                    .collect { (cuenta, region) ->
                        if (region != antes) {
                            antes = region
                            refresco?.cancelAndJoin()
                            fallo.value = null
                        }
                        if (cuenta != null) refrescar(otraVez = true)
                    }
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
                val enTele = episodios.deTmdb(serie, Episodio(temporada, 1, null, null)) ?: return@launch
                _temporadasEnLaTele.update { it + (serie.clave to enTele.temporada) }
            }
        }
    }

    /**
     * Pide Ideas si toca (otro día de Madrid, nada guardado o, con SIMKL, lo visto cambió); el resultado llega por
     * Room. Con [otraVez], si ya se estaba pidiendo, se vuelve a mirar al terminar (lo visto llegó entretanto).
     */
    fun refrescar(otraVez: Boolean = false) {
        if (refresco?.isActive == true) {
            if (otraVez) pendiente = true
            return
        }
        refresco = viewModelScope.launch {
            try {
                do {
                    pendiente = false
                    repo.refrescarSiToca()
                } while (pendiente)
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

    private fun mensaje(error: Throwable): Escrito = when (error) {
        is SinConexion -> Escrito { Frases.inicio.sinRedIdeas }
        is HttpException -> Escrito { Frases.cuentas.haRespondidoConError("Trakt", error.code()) }
        else -> Escrito { Frases.cuentas.sinLeer("Trakt") }
    }

    private companion object {
        val ERROR_FORZADO = Escrito { Frases.cuentas.haRespondidoConError("Trakt", 503) }
    }
}
