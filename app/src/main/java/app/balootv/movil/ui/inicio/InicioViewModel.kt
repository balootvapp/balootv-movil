package app.balootv.movil.ui.inicio

import app.balootv.cerebro.inicio.DiaDeEmision
import app.balootv.cerebro.inicio.SeriesSinSeguir
import kotlinx.coroutines.cancelAndJoin
import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.dominio.EpisodioSemana
import app.balootv.movil.dominio.SemanaDeTmdb
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import app.balootv.movil.EstadoForzado
import app.balootv.movil.dominio.Episodio
import app.balootv.movil.dominio.EpisodioVisto
import app.balootv.movil.dominio.Estreno
import app.balootv.movil.dominio.Inicio
import app.balootv.movil.dominio.ProximosEstrenos
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.dominio.SeguirViendo
import app.balootv.movil.dominio.SiguienteEpisodio
import app.balootv.movil.dominio.SinConexion
import app.balootv.movil.dominio.TarjetaSeguir
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.episodios.RepositorioEpisodios
import app.balootv.movil.episodios.diasEnFicha
import app.balootv.movil.episodios.paraEnsenarDeTmdb
import app.balootv.movil.estrenos.RepositorioEstrenos
import app.balootv.cerebro.simkl.FalloSimkl
import app.balootv.movil.trakt.EstadoCuenta
import app.balootv.movil.ui.lista.CUOTA_SIMKL
import app.balootv.movil.trakt.RepositorioTrakt
import app.balootv.movil.trakt.SiguientesEncontrados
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

sealed interface EstadoInicio {
    data object SinTrakt : EstadoInicio
    data object SesionCaducada : EstadoInicio
    data object Cargando : EstadoInicio

    /** Lo guardado en Room; [aviso] es la causa si el último refresco falló por algo que no es la red. */
    data class Datos(val inicio: Inicio, val aviso: Escrito? = null) : EstadoInicio

    /** Trakt no tiene nada a medias, ni esta semana, ni visto. [actualizadoEn] es null en el estado forzado. */
    data class Vacio(val actualizadoEn: Instant?) : EstadoInicio

    /** No hay nada que enseñar y el refresco falló; [hayCache] dice si lo guardado existe aunque esté vacío. */
    data class Error(val escrito: Escrito, val hayCache: Boolean) : EstadoInicio {
        val mensaje: String get() = escrito.texto
    }
}

/**
 * Inicio lee Room (`RepositorioTrakt.inicio()`) y pide a Trakt al abrir, al vincular y al tirar hacia abajo. Sin red
 * enseña lo guardado con la banda de «Sin conexión»; con la sesión caducada, «Vuelve a vincular».
 */
@HiltViewModel
class InicioViewModel @Inject constructor(
    private val repo: RepositorioTrakt,
    almacen: EstadoCuenta,
    estadoForzado: EstadoForzado,
    private val episodios: RepositorioEpisodios,
    private val estrenos: RepositorioEstrenos,
    private val reloj: Reloj,
    private val encontrados: SiguientesEncontrados,
    private val sinSeguir: SeriesSinSeguir? = null,
) : ViewModel() {

    private val forzado = estadoForzado.valor
    private val fallo = MutableStateFlow<Throwable?>(null)
    private val _refrescando = MutableStateFlow(false)
    private var refresco: Job? = null
    private var ultimoPedido: Instant? = null

    /** Para el indicador de tirar hacia abajo. */
    val refrescando: StateFlow<Boolean> = _refrescando.asStateFlow()

    private val _enLaTele = MutableStateFlow<Map<String, Episodio>>(emptyMap())

    /**
     * El episodio de cada serie de Seguir viendo como lo numera la tele, por `Titulo.clave`. Mientras no se sabe
     * (o si no se puede saber), la tarjeta enseña el de Trakt.
     */
    val enLaTele: StateFlow<Map<String, Episodio>> = _enLaTele.asStateFlow()
    private val pedidos = mutableSetOf<Pair<String, Episodio>>()

    /** Lo que dura el episodio a medias de cada tarjeta según la ficha (TMDB), por título y episodio de la cuenta. */
    private val duraciones = MutableStateFlow<Map<Pair<String, Episodio>, Int>>(emptyMap())

    /**
     * Las duraciones que se pidieron y no llegaron (la red caída un momento, o TMDB no la dice), con el número de la
     * tele con el que se preguntan: se piden otra vez cuando Inicio vuelve a leerse.
     */
    private val sinDuracion = mutableMapOf<Pair<String, Episodio>, Episodio>()

    /**
     * Los episodios de «Esta semana» como los numera la tele, por `EpisodioSemana.claveEpisodio`; los que no se saben
     * (o son iguales), faltan y se enseñan con el de Trakt. Van a [estado] en `EpisodioSemana.enTele`.
     */
    private val semanaEnLaTele = MutableStateFlow<Map<String, Episodio>>(emptyMap())
    private val pedidosSemana = mutableSetOf<String>()

    /** El día de cada uno según la ficha de la serie, por la misma clave: la fila y la ficha tienen que decir el mismo. */
    private val diaEnLaFicha = MutableStateFlow<Map<String, LocalDate>>(emptyMap())

    /** Lo visto de cada serie para lo que ya se ha buscado el siguiente (C8): una vez por cada par. */
    private val buscados = mutableSetOf<Pair<String, EpisodioVisto>>()

    /** Los próximos estrenos de las series vistas, de lo guardado; se piden con Inicio, una vez al día. */
    val proximos: StateFlow<List<Estreno>> = estrenos.series()
        .map { ProximosEstrenos.calcular(it, reloj.ahora().atZone(ZONA).toLocalDate()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * «Episodios de esta semana» sin el calendario de Trakt: el próximo episodio de TMDB de las series que se siguen,
     * de lo guardado con los estrenos. Se enseña cuando el calendario no trae nada (con SIMKL nunca lo trae).
     */
    val semanaDeTmdb: StateFlow<List<EpisodioSemana>> = estrenos.series()
        .map { SemanaDeTmdb.calcular(it, reloj.ahora().atZone(ZONA).toLocalDate()) }
        .combine(semanaEnLaTele) { semana, numerados -> semana.map { it.copy(enTele = numerados[it.claveEpisodio]) } }
        .combine(diaEnLaFicha, ::enSuDia)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * Las series que no salen en «Episodios de esta semana» aunque el calendario de Trakt las traiga: las que se han dejado de
     * seguir y las vistas que ya no cuentan (abandonadas, o puestas a cero sin ver nada después). Eso se mira una vez al día: si
     * después se ha visto algo de una, vuelve ya.
     */
    private val fueraDeLaSemana = combine(sinSeguir?.numeros ?: flowOf(emptySet()), estrenos.series(), estrenos.pedidoEn(), repo.inicio()) { noSeguidas, series, pedidoEn, inicio ->
        val retomadas = if (inicio == null || pedidoEn == null) emptySet() else
            (inicio.ultimos.map { it.titulo to it.vistoEn } + inicio.vistoHasta.map { it.titulo to it.episodio.vistoEn })
                .filter { (_, visto) -> visto > pedidoEn }.mapNotNullTo(HashSet()) { (t, _) -> t.ids.tmdb.takeIf { t.tipo == Tipo.SERIE } }
        noSeguidas + (series.filter { it.ultimaTemporadaVista <= 0 }.mapNotNull { it.titulo.ids.tmdb } - retomadas)
    }

    /** Lo guardado de Inicio, con la semana de las series que se siguen. */
    private val leido = combine(repo.inicio(), fueraDeLaSemana) { inicio, fuera ->
        inicio?.copy(semana = inicio.semana.filterNot { it.titulo.ids.tmdb in fuera })
    }

    val estado: StateFlow<EstadoInicio> = when (forzado) {
        "sintrakt" -> flowOf(EstadoInicio.SinTrakt)
        "cargando" -> flowOf(EstadoInicio.Cargando)
        "vacio", "sinred", "sinredvacio" -> flowOf(EstadoInicio.Vacio(null))
        "error" -> flowOf(EstadoInicio.Error(ERROR_FORZADO, hayCache = false))
        "demo" -> flowOf(EstadoInicio.Datos(DemoInicio.inicio))
        else -> combine(almacen.servicio, almacen.caducada, leido, fallo) { sesion, caducada, inicio, error ->
            when {
                sesion == null -> EstadoInicio.SinTrakt
                caducada -> EstadoInicio.SesionCaducada
                // C7: en Seguir viendo, lo que la tele reanuda y el siguiente episodio; lo demás de Trakt, fuera.
                else -> estadoDe(inicio?.let { it.copy(enCurso = it.enCurso.filter(SeguirViendo::sale)) }, error)
            }
        }.combine(semanaEnLaTele) { estado, numerados ->
            if (estado !is EstadoInicio.Datos || numerados.isEmpty()) return@combine estado
            val semana = estado.inicio.semana.map { it.copy(enTele = numerados[it.claveEpisodio]) }
            estado.copy(inicio = estado.inicio.copy(semana = semana))
        }.combine(diaEnLaFicha) { estado, dias ->
            if (estado !is EstadoInicio.Datos || dias.isEmpty()) estado
            else estado.copy(inicio = estado.inicio.copy(semana = enSuDia(estado.inicio.semana, dias)))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoInicio.Cargando)

    /** La fila de Seguir viendo: lo que está a medias y el siguiente de cada serie (C7 y C8). */
    val seguir: StateFlow<List<TarjetaSeguir>> = combine(estado, encontrados.porVisto, duraciones) { estado, siguientes, duraciones ->
        val inicio = (estado as? EstadoInicio.Datos)?.inicio ?: return@combine emptyList()
        val deCadaSerie = inicio.vistoHasta.mapNotNull { visto ->
            siguientes[visto.titulo.clave to visto.episodio]?.copy(titulo = visto.titulo)
        }
        // La duración de la ficha manda: la tarjeta dice lo mismo que la ficha y que la lista de episodios.
        SeguirViendo.fila(inicio.enCurso.map { e -> e.conDuracionDeFicha(e.episodio?.let { duraciones[e.titulo.clave to it] }) }, deCadaSerie)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        // Al abrir y cada vez que la sesión pasa a estar vinculada (vuelta de Ajustes), se pide a Trakt.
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
            viewModelScope.launch {
                repo.inicio().collect { inicio ->
                    inicio ?: return@collect
                    numerarComoLaTele(inicio)
                    buscarSiguientes(inicio)
                }
            }
            // Una serie que se vuelve a seguir no está en el calendario guardado si se pidió con ella apartada. Lo que se esté
            // pidiendo ahora puede ser de antes, así que se pide detrás.
            viewModelScope.launch {
                sinSeguir?.devueltas?.collect {
                    refresco?.join()
                    pedirATrakt(rueda = false)
                }
            }
            viewModelScope.launch { estrenos.series().collect { numerarSemana(SemanaDeTmdb.calcular(it, reloj.ahora().atZone(ZONA).toLocalDate())) } }
        }
    }

    /**
     * Un episodio se pregunta una vez por serie; si cambia (se vio otro), otra. Lo que dura, hasta que llegue: si la
     * primera vez falló, la tarjeta no puede quedarse sin «quedan…» mientras la ficha sí lo dice.
     */
    private fun numerarComoLaTele(inicio: Inicio) {
        inicio.enCurso.forEach { enCurso ->
            val episodio = enCurso.episodio ?: return@forEach
            val par = enCurso.titulo.clave to episodio
            if (!pedidos.add(par)) {
                sinDuracion.remove(par)?.let { enTele -> viewModelScope.launch { pedirDuracion(enCurso.titulo, par, enTele) } }
                return@forEach
            }
            viewModelScope.launch {
                // Sin límite de espera: este número también es el que se reproduce al tocar la tarjeta.
                val enTele = runCatching { episodios.enLaTele(enCurso.titulo, episodio) }.getOrNull()
                if (enTele != null && enTele != episodio) _enLaTele.update { it + (par.first to enTele) }
                pedirDuracion(enCurso.titulo, par, enTele ?: episodio)
            }
        }
        numerarSemana(inicio.semana)
    }

    /** Lo que dura [enTele] según la ficha, para la tarjeta de [par]; si no llega, queda apuntado para pedirlo otra vez. */
    private suspend fun pedirDuracion(serie: Titulo, par: Pair<String, Episodio>, enTele: Episodio) {
        val deFicha = runCatching { episodios.duracion(serie, enTele.temporada, enTele.numero) }.getOrNull()
        if (deFicha != null) duraciones.update { it + (par to deFicha) } else sinDuracion[par] = enTele
    }

    /** Los de la semana, como los numera la tele: una pregunta por episodio. */
    private fun numerarSemana(lista: List<EpisodioSemana>) {
        lista.forEach { semana ->
            val clave = semana.claveEpisodio
            if (!pedidosSemana.add(clave)) return@forEach
            viewModelScope.launch {
                val dias = runCatching { episodios.diasEnFicha(semana.titulo, semana.episodio, ZONA) }.getOrNull().orEmpty()
                DiaDeEmision.elSuyo(semana.emision.atZone(ZONA).toLocalDate(), dias)?.let { dia -> diaEnLaFicha.update { it + (clave to dia) } }
            }
            viewModelScope.launch {
                val enTele = episodios.paraEnsenarDeTmdb(semana.titulo, semana.episodio).takeIf { it != semana.episodio } ?: return@launch
                semanaEnLaTele.update { it + (clave to enTele) }
            }
        }
    }

    /** [semana] con cada episodio en el día de su ficha ([dias]), por orden y sin los que aquí ya salieron. */
    private fun enSuDia(semana: List<EpisodioSemana>, dias: Map<String, LocalDate>): List<EpisodioSemana> {
        if (dias.isEmpty()) return semana
        val hoy = reloj.ahora().atZone(ZONA).toLocalDate()
        return semana.map { it.conDiaDeFicha(dias[it.claveEpisodio], ZONA) }.filter { it.emision.atZone(ZONA).toLocalDate() >= hoy }.sortedBy { it.emision }
    }

    /**
     * El siguiente de cada serie (C8): lo visto pasa a la numeración de la tele (si no se sabe, se queda la de Trakt, como
     * hace la tele) y se busca en su lista de episodios. Sin lista (sin red, sin IMDb), esa serie no sale. Lo encontrado
     * va a [SiguientesEncontrados], que también mira la hoja.
     */
    private fun buscarSiguientes(inicio: Inicio) {
        inicio.vistoHasta.forEach { visto ->
            val clave = visto.titulo.clave to visto.episodio
            if (!buscados.add(clave)) return@forEach
            viewModelScope.launch {
                // Con el título del historial, como la tele: casa con su lista aunque las temporadas no cuadren.
                val deTrakt = Episodio(visto.episodio.temporada, visto.episodio.numero, visto.episodio.nombre, null)
                val enTele = episodios.enLaTele(visto.titulo, deTrakt) ?: deTrakt
                val lista = episodios.episodios(visto.titulo) ?: return@launch
                val ahora = reloj.ahora()
                val siguiente = SiguienteEpisodio.despues(enTele.temporada, enTele.numero, lista, ahora.atZone(ZONA).toLocalDate())
                    ?: return@launch
                encontrados.anotar(
                    clave,
                    TarjetaSeguir.Siguiente(visto.titulo, siguiente, SiguienteEpisodio.orden(visto.episodio.vistoEn, siguiente, ahora)),
                )
            }
        }
    }

    /** Pide Inicio a Trakt; si ya se está pidiendo, no hace nada. El resultado llega por Room. */
    fun refrescar() = pedirATrakt(rueda = true)

    /**
     * Al volver a Inicio (otra pestaña, la ficha o la app en segundo plano): lo que se haya visto en la tele entretanto,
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
            launch { pedirEstrenos() }
            sinSeguir?.repasarAparte()
            try {
                repo.refrescarInicio()
                fallo.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fallo.value = e
            } finally {
                _refrescando.value = false
            }
        }
    }

    /** Sin red o con un error, los estrenos se quedan como estaban: no son lo principal de Inicio. */
    private suspend fun pedirEstrenos() {
        try {
            estrenos.refrescarSiToca()
        } catch (_: SinConexion) {
        } catch (_: HttpException) {
        }
    }

    private fun estadoDe(inicio: Inicio?, error: Throwable?): EstadoInicio = when {
        inicio == null && error == null -> EstadoInicio.Cargando
        inicio == null -> EstadoInicio.Error(mensaje(error!!), hayCache = false)
        inicio.enCurso.isNotEmpty() || inicio.semana.isNotEmpty() || inicio.ultimos.isNotEmpty() || inicio.vistoHasta.isNotEmpty() ->
            // Sin red la banda ya lo dice; otro fallo se avisa sin vaciar la pantalla.
            EstadoInicio.Datos(inicio, aviso = error?.takeIf { it !is SinConexion }?.let(::mensaje))
        error != null && error !is SinConexion -> EstadoInicio.Error(mensaje(error), hayCache = true)
        else -> EstadoInicio.Vacio(inicio.actualizadoEn)
    }

    private fun mensaje(error: Throwable): Escrito = when (error) {
        is SinConexion -> Escrito { Frases.inicio.sinRed }
        is HttpException -> Escrito { Frases.cuentas.haRespondidoConError("Trakt", error.code()) }
        is FalloSimkl.CuotaAgotada -> Escrito { CUOTA_SIMKL }
        is FalloSimkl.Rechazo -> Escrito { Frases.cuentas.haRespondidoConError("SIMKL", error.codigo) }
        is FalloSimkl -> Escrito { Frases.cuentas.sinLeer("SIMKL") }
        else -> Escrito { Frases.cuentas.sinLeerTuCuenta }
    }

    private companion object {
        val ERROR_FORZADO = Escrito { Frases.cuentas.haRespondidoConError("Trakt", 503) }
        val ZONA: ZoneId get() = RegionEnUso.actual.zona
    }
}

/** Volver a la pestaña al poco (ir a la ficha y volver) no vuelve a pedir a Trakt. */
private val ENTRE_ENTRADAS: Duration = Duration.ofSeconds(30)
