package app.balootv.movil.ui.ajustes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.squareup.moshi.JsonDataException
import dagger.hilt.android.lifecycle.HiltViewModel
import app.balootv.movil.BuildConfig
import app.balootv.movil.EstadoForzado
import app.balootv.movil.dominio.Limites
import app.balootv.movil.trakt.AlmacenSesion
import app.balootv.movil.trakt.GrabadorRespuestas
import app.balootv.movil.trakt.TraktApi
import app.balootv.movil.trakt.dto.aLimites
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.tmdb.RepositorioTitulos
import app.balootv.movil.trakt.AvisoVinculacion
import app.balootv.movil.trakt.ColaEscrituras
import app.balootv.movil.trakt.ProgramadorSubida
import app.balootv.movil.trakt.RepositorioTrakt
import app.balootv.movil.trakt.SeriesOcultas
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

sealed interface EstadoTrakt {
    data object SinVincular : EstadoTrakt
    data class Caducada(val usuario: String) : EstadoTrakt
    data class Vinculada(val usuario: String, val limites: Limites?) : EstadoTrakt
}

/** Ajustes › Series ocultas: [series] null mientras se leen; [error], si Trakt no las ha dado. */
data class EstadoOcultas(val series: List<Titulo>? = null, val error: Boolean = false)

/** Una escritura aparcada, ya en llano: [que] es, [motivo], por qué no sube. */
data class AparcadaVista(val id: Long, val que: String, val motivo: String)

/**
 * [trakt] es `null` mientras se lee la sesión. [grabacion] es el resultado de «Guardar respuestas» (solo debug).
 */
data class EstadoAjustes(
    val trakt: EstadoTrakt?,
    val version: String,
    val depuracion: Boolean,
    val puedeGrabar: Boolean,
    val grabacion: String?,
    val ocultas: EstadoOcultas = EstadoOcultas(),
    val aparcadas: List<AparcadaVista> = emptyList(),
    /** Lo de otra cuenta que se descartó al vincular, en llano; null si nada. */
    val avisoVinculacion: String? = null,
)

@HiltViewModel
class AjustesViewModel @Inject constructor(
    private val almacen: AlmacenSesion,
    private val api: TraktApi,
    private val grabador: GrabadorRespuestas,
    estadoForzado: EstadoForzado,
    private val seriesOcultas: SeriesOcultas,
    private val cola: ColaEscrituras,
    private val subida: ProgramadorSubida,
    private val aviso: AvisoVinculacion,
    private val titulos: RepositorioTitulos,
    private val trakt: RepositorioTrakt,
) : ViewModel() {

    private val grabacion = MutableStateFlow<String?>(null)
    private val forzado = estadoForzado.valor
    private val ocultas = MutableStateFlow(EstadoOcultas())

    /** Las aparcadas con el nombre de su título (de la caché de fichas; si no se sabe, su id). */
    private val aparcadas = cola.aparcadas().map { lista ->
        lista.map { a ->
            val nombre = runCatching { titulos.ficha(a.operacion.tipo, a.operacion.tmdbId)?.titulo }.getOrNull()
            AparcadaVista(a.id, TextosCola.que(a.operacion, nombre), a.motivo)
        }
    }

    private val extras = combine(ocultas, aparcadas, aviso.descartadas) { o, a, d -> Triple(o, a, AvisoVinculacion.texto(d)) }

    val estado: StateFlow<EstadoAjustes> = combine(
        combine(almacen.sesion, almacen.caducada, ::Pair), almacen.limites, grabacion, extras,
    ) { (sesion, caducada), limites, grabado, (o, a, avisoVinculacion) ->
        val trakt = when {
            forzado == "sintrakt" -> EstadoTrakt.SinVincular
            forzado == "cargando" -> null
            sesion == null -> EstadoTrakt.SinVincular
            caducada -> EstadoTrakt.Caducada(sesion.usuario)
            else -> EstadoTrakt.Vinculada(sesion.usuario, limites)
        }
        EstadoAjustes(
            trakt, BuildConfig.VERSION_NAME, BuildConfig.DEBUG, grabador.disponible, grabado,
            ocultas = o,
            aparcadas = a,
            avisoVinculacion = avisoVinculacion,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        EstadoAjustes(null, BuildConfig.VERSION_NAME, BuildConfig.DEBUG, grabador.disponible, null),
    )

    init {
        viewModelScope.launch { refrescarCuenta() }
        // Al abrir y al volver de vincular.
        viewModelScope.launch {
            combine(almacen.sesion, almacen.caducada) { sesion, caducada -> sesion != null && !caducada }
                .distinctUntilChanged()
                .filter { it }
                .collect { leerOcultas() }
        }
    }

    /** Lee las series ocultas de Trakt (solo con sesión). */
    fun leerOcultas() {
        viewModelScope.launch {
            val sesion = almacen.sesion.first()
            if (sesion == null || almacen.caducada.first() || forzado != null) return@launch
            ocultas.value = EstadoOcultas()
            ocultas.value = try {
                EstadoOcultas(seriesOcultas.leer())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                EstadoOcultas(error = true)
            }
        }
    }

    /**
     * «Devolver»: sale de la lista al momento y va a la cola de subida; Inicio se vuelve a pedir para que salga ya en
     * Seguir viendo (lo que espera a subir no se da por oculto).
     */
    fun devolver(serie: Titulo) {
        ocultas.update { it.copy(series = it.series?.filterNot { s -> s.clave == serie.clave }) }
        viewModelScope.launch {
            seriesOcultas.devolver(serie)
            runCatching { trakt.refrescarInicio() }
        }
    }

    fun reintentarAparcada(id: Long) {
        viewModelScope.launch {
            cola.reintentarAparcada(id)
            subida.programar()
        }
    }

    fun descartarAparcada(id: Long) {
        viewModelScope.launch { cola.descartarAparcada(id) }
    }

    fun avisoVisto() = aviso.visto()

    /** Vuelve a leer los límites (y el usuario, si al vincular no se pudo) de `users/settings`. Sin red, se queda lo guardado. */
    private suspend fun refrescarCuenta() {
        val sesion = almacen.sesion.first() ?: return
        if (almacen.caducada.first()) return
        val ajustes = try {
            api.ajustesUsuario().takeIf { it.isSuccessful }?.body()
        } catch (e: IOException) {
            null
        } catch (e: JsonDataException) {
            null
        } ?: return
        ajustes.limits?.aLimites()?.let { almacen.guardarLimites(it) }
        val usuario = ajustes.user?.username
        if (sesion.usuario.isBlank() && !usuario.isNullOrBlank()) {
            almacen.sesion.first()?.let { almacen.guardar(it.copy(usuario = usuario)) }
        }
    }

    /** Solo local: `oauth/revoke` exige el secreto que la app de Trakt no tiene. La tele no se entera. */
    fun desvincular() {
        viewModelScope.launch { almacen.borrar() }
    }

    fun grabarRespuestas() {
        viewModelScope.launch {
            grabacion.value = "Guardando…"
            grabacion.value = try {
                "Guardadas ${grabador.grabar()} respuestas."
            } catch (e: IOException) {
                "No se han podido guardar: ${e.message}"
            }
        }
    }
}
