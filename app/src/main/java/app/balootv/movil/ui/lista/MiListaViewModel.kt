package app.balootv.movil.ui.lista

import kotlinx.coroutines.cancelAndJoin
import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.cerebro.idioma.RegionContenido
import app.balootv.cerebro.idioma.enUnaRegion
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import dagger.hilt.android.lifecycle.HiltViewModel
import app.balootv.movil.EstadoForzado
import app.balootv.movil.datos.ApuntadoDao
import app.balootv.movil.datos.aDominio
import app.balootv.movil.dominio.AccionesLista
import app.balootv.movil.dominio.Apuntado
import app.balootv.movil.dominio.EstadoApuntado
import app.balootv.movil.dominio.Servicio
import app.balootv.movil.dominio.Guardado
import app.balootv.movil.dominio.Ids
import app.balootv.movil.dominio.Inicio
import app.balootv.movil.dominio.ListaPersonal
import app.balootv.movil.dominio.Pendiente
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.dominio.SinConexion
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.dominio.Visto
import app.balootv.movil.dominio.aunNoLeida
import app.balootv.movil.tmdb.RepositorioTitulos
import app.balootv.cerebro.simkl.FalloSimkl
import app.balootv.movil.trakt.EstadoCuenta
import app.balootv.movil.trakt.ColaEscrituras
import app.balootv.movil.trakt.ProgramadorSubida
import app.balootv.movil.trakt.RepositorioTrakt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.time.Duration
import java.time.Instant
import javax.inject.Inject

sealed interface EstadoLista {
    data object SinTrakt : EstadoLista
    data object SesionCaducada : EstadoLista
    data object Cargando : EstadoLista

    /**
     * Lo guardado. [bloqueadasPorLimite] son las escrituras que Trakt no admitió por el límite de la cuenta;
     * [sinConexionDesde], la fecha de lo guardado si el último refresco se quedó sin
     * red; [aviso], la causa si falló por otra cosa.
     */
    data class Datos(
        val pendientes: List<FilaPendiente>,
        val vistasHacePoco: List<Visto>,
        val bloqueadasPorLimite: Int,
        val sinConexionDesde: Instant? = null,
        val aviso: Escrito? = null,
        /** Las listas propias de Trakt o SIMKL, una fila cada una, debajo de lo demás (solo se leen). */
        val listas: List<ListaPersonal> = emptyList(),
        /** El servicio vinculado, para decir de quién es el límite. */
        val servicio: Servicio = Servicio.TRAKT,
    ) : EstadoLista

    data object Vacio : EstadoLista

    /** No hay nada que enseñar y el refresco falló; [hayCache] dice si lo guardado existe aunque esté vacío. */
    data class Error(val escrito: Escrito, val hayCache: Boolean) : EstadoLista {
        val mensaje: String get() = escrito.texto
    }
}

/**
 * Un cartel de Mi lista: lo de la lista de seguimiento de Trakt o lo apuntado en el móvil ([local]), o los dos.
 * [sinSubir], que aún espera en la cola de escrituras.
 */
data class FilaPendiente(val titulo: Titulo, val local: Apuntado? = null, val sinSubir: Boolean = false)

/**
 * Mi lista lee Room (la lista de seguimiento de Trakt guardada, lo último visto de Inicio y lo apuntado en el móvil) y
 * pide la lista a Trakt al abrir, al vincular y al tirar hacia abajo. Lo visto o quitado en el móvil no sale aunque
 * Trakt aún lo tenga, mientras su baja espera en la cola. Lo apuntado en el móvil va el primero mientras no suba o si se
 * apuntó después de la última lectura de Trakt; después manda lo que diga Trakt.
 */
@HiltViewModel
class MiListaViewModel @Inject constructor(
    private val repo: RepositorioTrakt,
    apuntados: ApuntadoDao,
    private val titulos: RepositorioTitulos,
    private val acciones: AccionesLista,
    private val cola: ColaEscrituras,
    private val subida: ProgramadorSubida,
    almacen: EstadoCuenta,
    private val reloj: Reloj,
    estadoForzado: EstadoForzado,
) : ViewModel() {

    private val forzado = estadoForzado.valor
    private val fallo = MutableStateFlow<Throwable?>(null)
    private val _refrescando = MutableStateFlow(false)
    private var refresco: Job? = null
    private var ultimoPedido: Instant? = null

    /** Fichas de TMDB de lo que solo está en el móvil (para el cartel), por clave y región; se piden una vez cada una. */
    private val fichas = MutableStateFlow<Map<String, Titulo>>(emptyMap())
    private val fichasPedidas = mutableSetOf<String>()

    val refrescando: StateFlow<Boolean> = _refrescando.asStateFlow()

    private val trakt = combine(repo.pendientes(), repo.inicio(), repo.listasGuardadas(), repo.listasPersonales(), ::DeTrakt)

    private val locales = combine(
        apuntados.todas().map { lista -> lista.map { it.aDominio() } },
        fichas,
        cola.bloqueadasPorLimite(),
        cola.clavesPorSubir(),
        ::DelMovil,
    )

    val estado: StateFlow<EstadoLista> = when (forzado) {
        "sintrakt" -> flowOf(EstadoLista.SinTrakt)
        "cargando" -> flowOf(EstadoLista.Cargando)
        "vacio" -> flowOf(EstadoLista.Vacio)
        "error" -> flowOf(EstadoLista.Error(ERROR_FORZADO, hayCache = false))
        else -> combine(almacen.servicio, almacen.caducada, trakt, locales, fallo) { sesion, caducada, trakt, movil, error ->
            when {
                sesion == null -> EstadoLista.SinTrakt
                caducada -> EstadoLista.SesionCaducada
                else -> estadoDe(trakt, movil, error)
                    .let { if (it is EstadoLista.Datos) it.copy(servicio = sesion) else it }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoLista.Cargando)

    /** El Historial es de Trakt: con SIMKL o sin cuenta no se ofrece. */
    val conHistorial: StateFlow<Boolean> = almacen.servicio.map { it == Servicio.TRAKT }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        if (forzado == null || forzado == "datos") {
            viewModelScope.launch {
                // También al cambiar de servicio (de Trakt a SIMKL o al revés).
                // Y al cambiar de región: lo que se estaba pidiendo en la otra ya no se espera.
                var antes = RegionEnUso.actual
                combine(almacen.servicio, almacen.caducada, RegionEnUso.flujo) { servicio, caducada, region -> servicio.takeIf { !caducada } to region }
                    .distinctUntilChanged()
                    .collect { (servicio, region) ->
                        if (region != antes) {
                            antes = region
                            refresco?.cancelAndJoin()
                            fallo.value = null
                        }
                        if (servicio != null) refrescar()
                    }
            }
        }
    }

    /** Pide las listas a Trakt; si ya se están pidiendo, no hace nada. El resultado llega por Room. */
    fun refrescar() = pedirATrakt(rueda = true)

    /**
     * Al volver a Mi lista (otra pestaña, la ficha o la app en segundo plano): lo apuntado o visto en la tele entretanto,
     * sin la rueda de tirar y no más de una vez cada [ENTRE_ENTRADAS].
     */
    fun alEntrar() {
        val ultimo = ultimoPedido ?: return
        if (Duration.between(ultimo, reloj.ahora()) >= ENTRE_ENTRADAS) pedirATrakt(rueda = false)
    }

    private fun pedirATrakt(rueda: Boolean) {
        if (refresco?.isActive == true) return
        ultimoPedido = reloj.ahora()
        refresco = viewModelScope.launch {
            _refrescando.value = rueda
            try {
                repo.refrescarListas()
                fallo.value = null
                // SIMKL ha contestado, así que su límite diario ya pasó: lo que no subió por él vuelve a la cola solo,
                // como dice el aviso («Mañana se pone al día solo»), sin esperar a «Reintentar».
                if (cola.servicio() == Servicio.SIMKL && cola.bloqueadasPorLimite().first() > 0) {
                    cola.reintentarBloqueadas()
                    subida.programar()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fallo.value = e
            } finally {
                _refrescando.value = false
            }
        }
    }

    fun marcarVisto(titulo: Titulo) {
        viewModelScope.launch { acciones.marcarVisto(titulo) }
    }

    fun quitar(titulo: Titulo) {
        viewModelScope.launch { acciones.quitar(titulo) }
    }

    /** «Reintentar» de la banda del límite: lo bloqueado vuelve a la cola y se sube otra vez. */
    fun reintentarBloqueadas() {
        viewModelScope.launch {
            cola.reintentarBloqueadas()
            subida.programar()
        }
    }

    private fun estadoDe(trakt: DeTrakt, movil: DelMovil, error: Throwable?): EstadoLista {
        if (trakt.guardado == null && error == null) return EstadoLista.Cargando
        val (locales, fichas, _, porSubir) = movil
        val region = RegionEnUso.actual

        // La más reciente de cada título manda: si está vista o quitada, se oculta lo que tenga Trakt mientras su baja
        // espera en la cola; después manda Trakt (la tele pudo volver a apuntarlo).
        val ultimas = locales.sortedByDescending { it.fecha }.distinctBy { it.clave }
        val fuera = ultimas.filter { it.estado != EstadoApuntado.PENDIENTE && it.clave in porSubir }.map { it.clave }.toSet()
        val apuntadas = ultimas.filter { it.estado == EstadoApuntado.PENDIENTE }.associateBy { it.clave }
        val deTrakt = trakt.pendientes.filter { it.titulo.clave !in fuera }.map { pendiente ->
            val clave = pendiente.titulo.clave
            val local = apuntadas[clave]
            FilaPendiente(pendiente.titulo, local, sinSubir = local != null && clave in porSubir)
        }
        val enDeTrakt = deTrakt.map { it.titulo.clave }.toSet()
        val soloMovil = apuntadas.values
            .filter { it.clave !in enDeTrakt && it.aunNoLeida(trakt.guardado, sinSubir = it.clave in porSubir) }
            .map { local -> FilaPendiente(fichas[local.clave + region.enClave] ?: pedirFicha(local, region), local, sinSubir = local.clave in porSubir) }
        val pendientes = soloMovil + deTrakt
        val vistas = trakt.inicio?.ultimos.orEmpty().take(VISTAS)

        return when {
            pendientes.isNotEmpty() || vistas.isNotEmpty() || trakt.listas.isNotEmpty() -> EstadoLista.Datos(
                pendientes = pendientes,
                vistasHacePoco = vistas,
                bloqueadasPorLimite = movil.bloqueadas,
                sinConexionDesde = trakt.guardado?.takeIf { it.sinConexion }?.actualizadoEn,
                // Sin nada de Trakt guardado no hay fecha para la banda: el aviso lo dice, también sin red.
                aviso = error?.takeIf { trakt.guardado == null || it !is SinConexion }?.let(::mensaje),
                listas = trakt.listas,
            )
            trakt.guardado == null -> EstadoLista.Error(mensaje(error!!), hayCache = false)
            error != null && error !is SinConexion -> EstadoLista.Error(mensaje(error), hayCache = true)
            else -> EstadoLista.Vacio
        }
    }

    /**
     * El título a secas mientras llega la ficha de TMDB (que normalmente ya está en la caché de fichas). Si no llega
     * (sin red, TMDB caído), se vuelve a pedir la próxima vez que cambie la lista (al refrescar, al volver la red).
     */
    private fun pedirFicha(local: Apuntado, region: RegionContenido): Titulo {
        val clave = local.clave + region.enClave
        if (fichasPedidas.add(clave)) {
            viewModelScope.launch {
                val ficha = try {
                    enUnaRegion(region) { titulos.ficha(local.tipo, local.tmdbId) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (ficha == null) fichasPedidas.remove(clave) else fichas.update { it + (clave to ficha) }
            }
        }
        return Titulo(local.tipo, Ids(local.tmdbId), local.titulo)
    }

    private fun mensaje(error: Throwable): Escrito = when (error) {
        is SinConexion -> Escrito { Frases.miLista.sinRed }
        is HttpException -> Escrito { Frases.cuentas.haRespondidoConError("Trakt", error.code()) }
        is FalloSimkl.CuotaAgotada -> Escrito { CUOTA_SIMKL }
        is FalloSimkl.Rechazo -> Escrito { Frases.cuentas.haRespondidoConError("SIMKL", error.codigo) }
        is FalloSimkl -> Escrito { Frases.cuentas.sinLeer("SIMKL") }
        else -> Escrito { Frases.cuentas.sinLeerTuCuenta }
    }

    /**
     * Lo que es solo del móvil: lo apuntado, sus fichas, cuántas escrituras bloqueó el límite de Trakt y los
     * títulos con algo por subir.
     */
    private data class DelMovil(
        val apuntados: List<Apuntado>,
        val fichas: Map<String, Titulo>,
        val bloqueadas: Int,
        val porSubir: Set<String>,
    )

    private data class DeTrakt(
        val pendientes: List<Pendiente>,
        val inicio: Inicio?,
        val guardado: Guardado?,
        val listas: List<ListaPersonal>,
    )

    private companion object {
        const val VISTAS = 10
        val ERROR_FORZADO = Escrito { Frases.cuentas.haRespondidoConError("Trakt", 503) }
    }
}

/** Volver a la pestaña al poco (ir a la ficha y volver) no vuelve a pedir a Trakt. */
private val ENTRE_ENTRADAS: Duration = Duration.ofSeconds(30)
