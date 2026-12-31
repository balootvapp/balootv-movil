package app.balootv.movil.ui.ajustes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import com.squareup.moshi.JsonDataException
import dagger.hilt.android.lifecycle.HiltViewModel
import app.balootv.movil.BuildConfig
import app.balootv.movil.EstadoForzado
import app.balootv.movil.dominio.Limites
import app.balootv.cerebro.simkl.ConfigSimkl
import app.balootv.movil.simkl.AlmacenSimkl
import app.balootv.movil.simkl.Vinculaciones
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
import app.balootv.movil.trakt.RepositorioVistos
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

/** SIMKL en Ajustes; [NoDisponible] si la app se compiló sin su identificador. */
sealed interface EstadoSimkl {
    data object NoDisponible : EstadoSimkl
    data object SinVincular : EstadoSimkl
    data class Caducada(val usuario: String) : EstadoSimkl
    data class Vinculada(val usuario: String) : EstadoSimkl
}

/** Ajustes › Series ocultas: [series] null mientras se leen; [error], si Trakt no las ha dado. */
data class EstadoOcultas(val series: List<Titulo>? = null, val error: Boolean = false)

/** Una escritura aparcada, ya en llano: [que] es, [motivo], por qué no sube. */
data class AparcadaVista(val id: Long, val dice: Escrito, val porque: Escrito) {
    val que: String get() = dice.texto
    val motivo: String get() = porque.texto
}

/**
 * [trakt] es `null` mientras se lee la sesión. [grabacion] es el resultado de «Guardar respuestas» (solo debug).
 */
data class EstadoAjustes(
    val trakt: EstadoTrakt?,
    val version: String,
    val depuracion: Boolean,
    val puedeGrabar: Boolean,
    val grabacion: Escrito?,
    val ocultas: EstadoOcultas = EstadoOcultas(),
    val aparcadas: List<AparcadaVista> = emptyList(),
    /** Lo de otra cuenta que se descartó al vincular, en llano; null si nada. */
    val avisoVinculacion: Escrito? = null,
    /** null mientras se lee la sesión. */
    val simkl: EstadoSimkl? = null,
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
    private val vistos: RepositorioVistos,
    simkl: AlmacenSimkl,
    private val vinculaciones: Vinculaciones,
    configSimkl: ConfigSimkl,
) : ViewModel() {

    private val estadoSimkl = combine(simkl.sesion, simkl.caducada) { sesion, caducada ->
        when {
            !configSimkl.disponible -> EstadoSimkl.NoDisponible
            sesion == null -> EstadoSimkl.SinVincular
            caducada -> EstadoSimkl.Caducada(sesion.usuario)
            else -> EstadoSimkl.Vinculada(sesion.usuario)
        }
    }

    private val grabacion = MutableStateFlow<Escrito?>(null)
    private val forzado = estadoForzado.valor
    private val ocultas = MutableStateFlow(EstadoOcultas())

    /** Las aparcadas con el nombre de su título (de la caché de fichas; si no se sabe, su id). */
    private val aparcadas = cola.aparcadas().map { lista ->
        lista.map { a ->
            val nombre = runCatching { titulos.ficha(a.operacion.tipo, a.operacion.tmdbId)?.titulo }.getOrNull()
            AparcadaVista(a.id, Escrito { TextosCola.que(a.operacion, nombre) }, a.motivo)
        }
    }

    private val extras = combine(ocultas, aparcadas, aviso.descartadas, estadoSimkl) { o, a, d, s ->
        Extras(o, a, d.takeIf { it > 0 }?.let { Escrito { AvisoVinculacion.texto(it).orEmpty() } }, s)
    }

    private data class Extras(val ocultas: EstadoOcultas, val aparcadas: List<AparcadaVista>, val aviso: Escrito?, val simkl: EstadoSimkl)

    val estado: StateFlow<EstadoAjustes> = combine(
        combine(almacen.sesion, almacen.caducada, ::Pair), almacen.limites, grabacion, extras,
    ) { (sesion, caducada), limites, grabado, extras ->
        val trakt = when {
            forzado == "sintrakt" -> EstadoTrakt.SinVincular
            forzado == "cargando" -> null
            forzado == "datos" || forzado == "error" -> EstadoTrakt.Vinculada("usuario", Limites(5, 250, 250, 100))
            sesion == null -> EstadoTrakt.SinVincular
            caducada -> EstadoTrakt.Caducada(sesion.usuario)
            else -> EstadoTrakt.Vinculada(sesion.usuario, limites)
        }
        EstadoAjustes(
            trakt, BuildConfig.VERSION_NAME, BuildConfig.DEBUG, grabador.disponible, grabado,
            ocultas = when (forzado) {
                "datos" -> DEMO_OCULTAS
                "error" -> EstadoOcultas(error = true)
                else -> extras.ocultas
            },
            aparcadas = if (forzado == "datos") DEMO_APARCADAS else extras.aparcadas,
            avisoVinculacion = extras.aviso,
            simkl = if (forzado == "cargando") null else extras.simkl,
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

    private companion object {
        /** Para las capturas de Ajustes › Cuenta (`balootv.estado datos`, solo en la de depuración): títulos inventados. */
        val DEMO_OCULTAS = EstadoOcultas(
            listOf(
                Titulo(app.balootv.movil.dominio.Tipo.SERIE, app.balootv.movil.dominio.Ids(1), "Serie de muestra", anio = 2019),
                Titulo(app.balootv.movil.dominio.Tipo.SERIE, app.balootv.movil.dominio.Ids(2), "Otra serie de muestra", anio = 2023),
            ),
        )
        val DEMO_APARCADAS = listOf(
            AparcadaVista(1, Escrito.fijo("Marcar vista «Película de muestra»"), Escrito.fijo("No la encuentra con ese identificador.")),
        )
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
        // Con un estado forzado (capturas) las series son inventadas: nada va a Trakt.
        if (forzado != null) return
        viewModelScope.launch {
            seriesOcultas.devolver(serie)
            runCatching { trakt.refrescarInicio() }
        }
    }

    fun reintentarAparcada(id: Long) {
        if (forzado != null) return
        viewModelScope.launch {
            cola.reintentarAparcada(id)
            subida.programar()
        }
    }

    fun descartarAparcada(id: Long) {
        if (forzado != null) return
        viewModelScope.launch {
            if (!cola.descartarAparcada(id)) return@launch
            vistos.volverABajar()
            // Sin red, o si falla, se baja en el siguiente refresco.
            runCatching { trakt.refrescarTrasSubir() }
        }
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
        viewModelScope.launch { vinculaciones.desvincularTrakt() }
    }

    /** Solo en este aparato: el permiso de SIMKL caduca solo. Lo apuntado, lo visto y la cola se quedan. */
    fun desvincularSimkl() {
        viewModelScope.launch { vinculaciones.desvincularSimkl() }
    }

    fun grabarRespuestas() {
        viewModelScope.launch {
            grabacion.value = Escrito { Frases.ajustes.guardando }
            grabacion.value = try {
                val n = grabador.grabar()
                Escrito { Frases.ajustes.respuestasGuardadas(n) }
            } catch (e: IOException) {
                Escrito { Frases.ajustes.respuestasSinGuardar(e.message.orEmpty()) }
            }
        }
    }
}
