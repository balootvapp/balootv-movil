package app.balootv.movil.ui.ficha

import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.cerebro.idioma.RegionContenido
import app.balootv.cerebro.idioma.enUnaRegion
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import app.balootv.cerebro.catalogo.LoVistoDeTemporada
import app.balootv.cerebro.catalogo.OpcionEpisodio
import app.balootv.cerebro.inicio.PausaSuperada
import app.balootv.movil.dominio.AccionesEpisodio
import app.balootv.movil.dominio.MarcaEpisodio
import app.balootv.movil.dominio.MarcasEpisodios
import app.balootv.movil.trakt.ColaEscrituras
import app.balootv.movil.trakt.EstadoCuenta
import app.balootv.movil.dominio.EnCurso
import app.balootv.movil.dominio.EpisodioTele
import app.balootv.movil.dominio.Inicio
import app.balootv.movil.dominio.RecienVisto
import app.balootv.movil.dominio.RecienVistos
import app.balootv.movil.dominio.TerminadoAqui
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.episodios.RepositorioEpisodios
import app.balootv.movil.simkl.HistorialGuardado
import app.balootv.movil.tmdb.RepositorioTitulos
import app.balootv.movil.trakt.RepositorioTrakt
import app.balootv.movil.trakt.RepositorioVistos
import app.balootv.movil.trakt.SiguientesEncontrados
import app.balootv.movil.ui.Ruta
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

/** Si hay una cuenta vinculada en la que escribir. */
private fun EstadoCuenta.hay(): Flow<Boolean> = servicio.map { it != null }.distinctUntilChanged()

/** NADA en una película; ERROR si Cinemeta no ha dado los episodios (sin red o sin IMDb). */
enum class CargaEpisodios { NADA, CARGANDO, LISTO, ERROR }

/**
 * La sección «Episodios» de la ficha de una serie, en la numeración de la tele: [temporada] es la que se mira y
 * [episodios], los suyos; [elegido], el que se reproducirá (null: el que toca); [enCurso], el que está a
 * medias en Trakt, ya como lo numera la tele, y [progreso], lo que lleva visto (la barra de su fila); [vistos], los
 * que están vistos en Trakt (su ✓), también como los numera la tele; [anios], el año de cada temporada.
 */
data class EstadoEpisodios(
    val carga: CargaEpisodios = CargaEpisodios.CARGANDO,
    val temporadas: List<Int> = emptyList(),
    val anios: Map<Int, String> = emptyMap(),
    val temporada: Int? = null,
    val episodios: List<EpisodioTele> = emptyList(),
    /**
     * Con los especiales abiertos, los de la temporada en que se estaba: «Reproducir» sigue con ella, porque unos especiales no dicen
     * por dónde va la serie. En una temporada de la que no ha salido nada, los de la que toca. Vacía en las demás y si la serie solo tiene
     * especiales.
     */
    val deLaSerie: List<EpisodioTele> = emptyList(),
    val elegido: EpisodioTele? = null,
    /** El que se pidió al abrir la ficha («Episodios de esta semana») si aún no ha salido: se dice cuándo sale y el botón pone el que toca. */
    val anunciado: EpisodioTele? = null,
    val enCurso: Pair<Int, Int>? = null,
    val progreso: Float? = null,
    val vistos: Set<Pair<Int, Int>> = emptySet(),
    /** Lo que dura [enCurso] según TMDB, para «termina a las»; null mientras no se sabe. */
    val duracionEnCurso: Int? = null,
    /** El último terminado en este aparato, como lo numera la tele: el que toca va detrás. Null si no hay ninguno. */
    val ultimoTerminado: Pair<Int, Int>? = null,
    /** Si la cuenta ya ha dicho lo visto (o no hay cuenta): antes no se ofrece marcar la temporada, que contaría dos veces lo que ya lo estaba. */
    val vistosSabidos: Boolean = false,
    /** Con cuenta, lo que se marca se escribe en ella; lo dice la pregunta de la temporada. */
    val conCuenta: Boolean = true,
)

private fun EpisodioTele.emitido(ahora: Instant) = emision?.isAfter(ahora) == false

private fun EstadoEpisodios.vistosDe(temporada: Int): Set<Int> = vistos.filter { it.first == temporada }.mapTo(HashSet()) { it.second }

private fun EstadoEpisodios.emitidosDe(temporada: Int, ahora: Instant): List<EpisodioTele> =
    episodios.filter { it.temporada == temporada && it.emitido(ahora) }

/** Lo que ofrece el menú de [episodio]; vacío si aún no se ha emitido (no hay nada que marcar). */
fun opcionesDelEpisodio(e: EstadoEpisodios, episodio: EpisodioTele, ahora: Instant): List<OpcionEpisodio> {
    val visto = episodio.temporada to episodio.numero in e.vistos
    if (!visto && episodio.emision?.isAfter(ahora) == true) return emptyList()
    return LoVistoDeTemporada.opciones(visto, e.emitidosDe(episodio.temporada, ahora).map { it.numero }, e.vistosDe(episodio.temporada), e.vistosSabidos)
}

/** Los episodios que cambia [opcion] al elegirla en el menú de [episodio]. */
fun episodiosQueCambia(e: EstadoEpisodios, episodio: EpisodioTele, opcion: OpcionEpisodio, ahora: Instant): List<EpisodioTele> {
    val vistos = e.vistosDe(episodio.temporada)
    return when (opcion) {
        // La cuenta ha podido contestar con el menú abierto: si ya está como se pide, no se repite.
        OpcionEpisodio.MARCAR_VISTO -> listOf(episodio).filter { it.numero !in vistos }
        OpcionEpisodio.MARCAR_NO_VISTO -> listOf(episodio)
        OpcionEpisodio.MARCAR_TEMPORADA -> {
            val emitidos = e.emitidosDe(episodio.temporada, ahora)
            val faltan = LoVistoDeTemporada.porMarcar(emitidos.map { it.numero }, vistos).toSet()
            emitidos.filter { it.numero in faltan }
        }
        OpcionEpisodio.DESMARCAR_TEMPORADA ->
            LoVistoDeTemporada.porQuitar(vistos).map { n -> e.episodios.firstOrNull { it.temporada == episodio.temporada && it.numero == n } ?: EpisodioTele(episodio.temporada, n, null) }
    }
}

/**
 * Elegir episodio desde el móvil. Los episodios salen de Cinemeta, como en la tele, y cada temporada se pone
 * en castellano con TMDB al abrirla. Se abre en la temporada de lo que está a medias; si no hay nada, en la del siguiente
 * episodio que ha encontrado Inicio ([SiguientesEncontrados]) y, si tampoco, en la primera.
 * Tocar un episodio solo lo elige; lo manda el botón de la ficha.
 */
@HiltViewModel
class EpisodiosViewModel(
    private val tipo: Tipo,
    private val tmdbId: Int,
    private val titulos: RepositorioTitulos,
    private val repositorio: RepositorioEpisodios,
    private val inicio: () -> Flow<Inicio?>,
    private val encontrados: SiguientesEncontrados = SiguientesEncontrados(),
    /** Temporada y número del episodio en que se abre la ficha («Episodios de esta semana»); null, en el que toca. */
    private val abrirEn: Pair<Int, Int>? = null,
    /** Lo recién visto en este aparato: un episodio terminado aquí lleva su ✓ sin esperar a que la cuenta lo devuelva. */
    private val recien: StateFlow<Map<String, RecienVisto>> = MutableStateFlow(emptyMap()),
    /** Las series marcadas enteras como vistas (true) o no vistas (false) aquí que aún no han subido a la cuenta, por `Titulo.clave`. */
    private val recienMarcadas: Flow<Map<String, Boolean>> = MutableStateFlow(emptyMap()),
    /** Lo que hay guardado en el aparato de lo visto de una serie (con SIMKL): cuando cambia, se vuelven a mirar sus ✓. */
    private val vistosGuardados: (Titulo) -> Flow<Any?> = { flowOf(null) },
    private val ahora: () -> Instant = Instant::now,
    /** Los episodios marcados a mano aquí que siguen valiendo, por `Titulo.clave` ([MarcasEpisodios.vigentes]). */
    private val marcas: (clave: String) -> Flow<List<MarcaEpisodio>> = { flowOf(emptyList()) },
    private val conCuenta: Flow<Boolean> = flowOf(true),
    private val acciones: AccionesEpisodio = AccionesEpisodio { _, _, _, _ -> },
) : ViewModel() {

    @Inject constructor(
        guardado: SavedStateHandle,
        titulos: RepositorioTitulos,
        repositorio: RepositorioEpisodios,
        trakt: RepositorioTrakt,
        encontrados: SiguientesEncontrados,
        recien: RecienVistos,
        vistos: RepositorioVistos,
        historial: HistorialGuardado,
        marcas: MarcasEpisodios,
        cola: ColaEscrituras,
        cuenta: EstadoCuenta,
        acciones: AccionesEpisodio,
    ) : this(
        guardado.toRoute<Ruta.Ficha>().let { ruta -> Tipo.entries.first { it.tmdb == ruta.tipo } },
        guardado.toRoute<Ruta.Ficha>().tmdbId,
        titulos, repositorio, trakt::inicio, encontrados,
        guardado.toRoute<Ruta.Ficha>().let { r -> r.temporada?.let { t -> r.episodio?.let { t to it } } },
        recien.puntos, vistos.recienMarcadas, historial::episodios,
        marcas = { marcas.vigentes(it, cuenta.hay(), cola.clavesPorSubir()) }, conCuenta = cuenta.hay(), acciones = acciones,
    )

    private val _estado = MutableStateFlow(EstadoEpisodios(carga = if (tipo == Tipo.SERIE) CargaEpisodios.CARGANDO else CargaEpisodios.NADA))
    val estado: StateFlow<EstadoEpisodios> = _estado.asStateFlow()

    private var serie: Titulo? = null
    private var todos: List<EpisodioTele> = emptyList()

    /** La temporada por la que se iba al abrir la ficha: de ahí sale el que toca mientras se mira una de la que no ha salido nada. */
    private var laDeLaSerie: Int? = null

    /** Los terminados aquí, antes de abrir la ficha o con ella abierta, del más viejo al más nuevo y como los numera la tele: se suman a lo que diga la cuenta. */
    private val terminadosAqui = linkedSetOf<Pair<Int, Int>>()

    /** El episodio a medias según Inicio, como lo numera la tele, y lo que lleva visto. Si está en [terminadosAqui], es una pausa de antes y no se enseña. */
    private var aMedias: Pair<Pair<Int, Int>, Float>? = null

    /** Cuándo se dejó [aMedias]: marcar después como visto ese episodio o uno posterior hace que deje de mandar. */
    private var pausadoEn: Instant? = null

    /** Los que la cuenta da por vistos, aparte: uno de [terminadosAqui] puede dejar de estarlo y estos no. */
    private var vistosEnCuenta: Set<Pair<Int, Int>> = emptySet()

    /** Los emitidos, si la serie se ha marcado aquí entera como vista: su ✓ sale ya, sin esperar a que suba. */
    private var marcadosAqui: Set<Pair<Int, Int>> = emptySet()

    /** Los marcados a mano desde su menú: mandan sobre la cuenta, que tarda en enterarse. */
    private var marcasAqui: List<MarcaEpisodio> = emptyList()

    /** La serie se acaba de marcar aquí como no vista y aún no ha subido: lo que diga la cuenta es de antes. */
    private var desmarcada = false

    /** Lo que la cuenta daba por visto al marcarla como no vista. Lo guardado lo sigue trayendo un rato después de subir, y no cuenta. */
    private var vistosDeAntes: Set<Pair<Int, Int>>? = null

    /** Las temporadas ya puestas en el idioma de cada región, para no volver a pedirlas al ir y venir. */
    private val traducidas = mutableMapOf<Pair<Int, RegionContenido>, List<EpisodioTele>>()

    /** Las que se están poniendo ahora. */
    private val traduciendo = mutableSetOf<Pair<Int, RegionContenido>>()

    init {
        if (tipo == Tipo.SERIE) {
            cargar()
            viewModelScope.launch { RegionEnUso.flujo.drop(1).collect { otraRegion() } }
        }
    }

    /** Los episodios son los mismos; cambian sus nombres. La temporada abierta y el elegido se quedan. */
    private fun otraRegion() {
        val temporada = _estado.value.temporada ?: return
        _estado.update {
            it.copy(
                episodios = deTemporada(temporada),
                deLaSerie = it.deLaSerie.firstOrNull()?.let { e -> deTemporada(e.temporada) }.orEmpty(),
                elegido = it.elegido?.let { elegido -> todos.firstOrNull { e -> elegido.mismo(e) } },
            )
        }
        traducir(temporada)
    }

    fun reintentar() {
        if (tipo == Tipo.SERIE) cargar()
    }

    fun elegirTemporada(temporada: Int) {
        val otra = laDeLaSerie?.takeIf { temporada > 0 && it != temporada && !haEmpezado(temporada) }
        _estado.update {
            it.copy(
                temporada = temporada, episodios = deTemporada(temporada),
                deLaSerie = when {
                    otra != null -> deTemporada(otra)
                    temporada > 0 -> emptyList()
                    (it.temporada ?: 0) > 0 -> it.deLaSerie.ifEmpty { it.episodios }
                    else -> it.deLaSerie
                },
            )
        }
        traducir(temporada)
        otra?.let(::traducir)
    }

    private fun haEmpezado(temporada: Int) = todos.any { it.temporada == temporada && it.emision?.isAfter(ahora()) != true }

    /** Tocar el elegido otra vez lo suelta: el botón vuelve a poner el que toca. */
    fun elegir(episodio: EpisodioTele) {
        _estado.update { it.copy(elegido = if (it.elegido.mismo(episodio)) null else episodio) }
    }

    private fun cargar() {
        _estado.update { it.copy(carga = CargaEpisodios.CARGANDO) }
        viewModelScope.launch {
            val titulo = titulos.ficha(tipo, tmdbId)
            val lista = titulo?.let { repositorio.episodios(it) }.orEmpty()
            // Al final, como en la tele.
            val especiales = titulo?.let { repositorio.especiales(it) }.orEmpty()
            if (titulo == null || lista.isEmpty() && especiales.isEmpty()) {
                _estado.update { it.copy(carga = CargaEpisodios.ERROR) }
                return@launch
            }
            serie = titulo
            todos = lista + especiales
            val temporadas = todos.map { it.temporada }.distinct()
            // Lo terminado aquí antes de abrir la ficha (y venir, por ejemplo, de Buscar): la cuenta aún puede no traerlo.
            val alAbrir = recien.value[titulo.clave]
            val terminados = alAbrir?.terminadosVigentes(ahora()).orEmpty()
            terminados.mapTo(terminadosAqui) { it.temporada to it.numero }
            val enInicio = enCurso(titulo)
            // Una pausa casi a cero (o casi al final) no es «a medias»: es el que toca, sin barra, como en «Seguir viendo».
            aMedias = enInicio?.takeIf { it.empezado }?.enTele?.takeIf { (episodio, _) -> episodio.first in temporadas }
            pausadoEn = enInicio?.en
            // Una pausa de la cuenta en un episodio ya terminado aquí es de antes.
            val pausa = enInicio?.takeIf { it.enTele.first !in terminadosAqui }
            val enCurso = aMediasVigente()?.first
            // Pedido un episodio (de «Episodios de esta semana»), se abre en él y queda elegido, si ya ha salido. Si la lista no lo tiene, como
            // siempre.
            val pedido = abrirEn?.let { (t, n) -> todos.firstOrNull { it.temporada == t && it.numero == n } }
            // La de la serie, sin los especiales: por donde va.
            suspend fun laQueToca(siNoSeSabe: Int = temporadas.first()) = terminados.lastOrNull { it.temporada > 0 }?.let { temporadaTras(it, lista) }
                ?: siguiente(titulo)?.takeIf { it in temporadas } ?: siNoSeSabe
            val temporada = pedido?.temporada ?: abrirEn?.first?.takeIf { it in temporadas }
                ?: enCurso?.first ?: pausa?.enTele?.first?.first?.takeIf { it in temporadas } ?: laQueToca()
            val (elegido, anunciado) = if (pedido?.emision?.isAfter(ahora()) == true) null to pedido else pedido to null
            // Con uno por salir, «Reproducir» pone el que toca, que puede ser de otra temporada.
            val laDeAhora = when {
                lista.isEmpty() -> temporada
                anunciado != null -> (enCurso?.first ?: laQueToca(siNoSeSabe = temporada)).let { suya ->
                    if (suya > 0 && haEmpezado(suya)) suya else temporadas.filter { it > 0 && haEmpezado(it) }.maxOrNull() ?: suya
                }
                temporada > 0 -> temporada
                else -> laQueToca()
            }
            laDeLaSerie = laDeAhora.takeIf { it > 0 }
            val deLaSerie = if (laDeAhora == temporada) emptyList() else deTemporada(laDeAhora)
            _estado.update {
                it.copy(
                    vistos = losVistos(),
                    carga = CargaEpisodios.LISTO, temporadas = temporadas, anios = aniosTemporada(lista), temporada = temporada,
                    episodios = deTemporada(temporada), deLaSerie = deLaSerie, enCurso = enCurso, progreso = aMediasVigente()?.second, elegido = elegido ?: it.elegido, anunciado = anunciado,
                    ultimoTerminado = elUltimoTerminado(),
                )
            }
            traducir(temporada)
            if (laDeAhora != temporada) traducir(laDeAhora)
            medirEnCurso(titulo, enCurso)
            // Marcada aquí entera como vista o no vista: sus ✓ salen o se quitan ya, sin esperar a que suba ni a volver a
            // abrir la ficha. Al subir deja de estar en la cola (null) y se queda como está hasta que la cuenta diga.
            // Si ya estaba desmarcada al abrir la ficha, lo que hay en [terminadosAqui] se ha terminado después y se queda.
            launch {
                var alAbrirla = true
                recienMarcadas.map { it[titulo.clave] }.distinctUntilChanged().collect { vista ->
                    val ahoraMismo = !alAbrirla
                    alAbrirla = false
                    desmarcada = vista == false
                    when (vista) {
                        true -> {
                            vistosDeAntes = null
                            marcadosAqui = todos.filter { it.temporada > 0 && it.emision?.isAfter(ahora()) == false }.mapTo(HashSet()) { it.temporada to it.numero }
                        }
                        false -> {
                            vistosDeAntes = vistosEnCuenta
                            vistosEnCuenta = emptySet()
                            marcadosAqui = emptySet()
                            if (ahoraMismo) terminadosAqui.clear()
                        }
                        null -> return@collect
                    }
                    ponerVistos()
                }
            }
            // Aparte: la lista no espera a la cuenta, y si falla no hay ✓. Se pregunta otra vez cuando Inicio dice que
            // de esta serie se ha visto otro episodio (al volver del reproductor con uno terminado) y cuando cambia lo
            // guardado de ella (al marcarla entera, después de subir).
            launch {
                combine(
                    inicio().map { it?.vistoHasta.orEmpty().filter { v -> v.titulo.clave == titulo.clave }.map { v -> v.episodio.temporada to v.episodio.numero } },
                    vistosGuardados(titulo), ::Pair,
                )
                    .distinctUntilChanged()
                    .collect {
                        repositorio.vistos(titulo)?.let { vistos ->
                            if (desmarcada) vistosDeAntes = vistos
                            vistosEnCuenta = if (desmarcada || vistos == vistosDeAntes) emptySet() else vistos
                            _estado.update { it.copy(vistosSabidos = true) }
                            ponerVistos()
                        }
                    }
            }
            launch { marcas(titulo.clave).collect { marcasAqui = it; ponerVistos(); ponerEnCurso(titulo) } }
            // Sin cuenta no hay a quién esperar: lo visto es lo de aquí.
            launch { conCuenta.collect { hay -> _estado.update { it.copy(conCuenta = hay, vistosSabidos = it.vistosSabidos || !hay) } } }
            // Al volver del reproductor con un episodio terminado, su ✓ sale ya: lo guardado de la cuenta no lo trae
            // hasta que Inicio se refresca, y con la ficha delante nadie lo refresca. Vale el punto tal como se anota al
            // salir, que va como lo numera la tele; después se completa con la numeración de la cuenta (mismo instante)
            // y eso ya no se mira. Lo de antes de abrir la ficha ya está contado arriba.
            // «Terminado» lo anota cualquier aviso pasado el umbral, también una pausa: si después llega un punto del
            // mismo episodio más atrás (se retrocedió y se salió), la cuenta no lo da por visto y aquí pierde su ✓.
            launch {
                recien.map { it[titulo.clave]?.takeIf { r -> r.en != alAbrir?.en } }.distinctUntilChangedBy { it?.en }.collect { r ->
                    // De uno terminado se sabe el número de la tele aunque el punto llegue ya completado.
                    if (r == null) return@collect
                    val episodio = r.terminados.lastOrNull { it.en == r.en }?.let { it.temporada to it.numero }
                        ?: r.episodio?.let { it.temporada to it.numero } ?: return@collect
                    // Se quita antes de ponerlo para que quede el último.
                    val estaba = terminadosAqui.remove(episodio)
                    if (r.terminado) terminadosAqui += episodio else if (!estaba) return@collect
                    ponerVistos()
                    ponerEnCurso(titulo)
                }
            }
            // Al volver del reproductor, el episodio a medias y su barra son los nuevos; la temporada abierta no cambia.
            launch {
                inicio().map { it?.enCurso?.firstOrNull { e -> e.titulo.clave == titulo.clave } }.distinctUntilChanged().drop(1).collect { e ->
                    pausadoEn = e?.pausadoEn
                    aMedias = e?.takeIf { it.empezado() }?.let { enLaTele(titulo, it) }?.takeIf { (episodio, _) -> episodio.first in temporadas }
                    ponerEnCurso(titulo)
                }
            }
        }
    }

    /** Lo de la cuenta con lo marcado a mano encima; lo terminado aquí cuenta siempre: al desmarcarlo sale de [terminadosAqui]. */
    private fun losVistos(): Set<Pair<Int, Int>> {
        val (si, no) = marcasAqui.partition { it.visto }
        return vistosEnCuenta + marcadosAqui + si.map { it.temporada to it.numero } - no.map { it.temporada to it.numero }.toSet() + terminadosAqui
    }

    private fun ponerVistos() = _estado.update { it.copy(vistos = losVistos(), ultimoTerminado = elUltimoTerminado()) }

    /** Un especial no dice por dónde va la serie. */
    private fun elUltimoTerminado() = terminadosAqui.lastOrNull { it.first > 0 }

    /** Una opción del menú de [episodio]: cambia lo que diga al momento y la cuenta se entera después. */
    fun marcar(episodio: EpisodioTele, opcion: OpcionEpisodio) {
        val titulo = serie ?: return
        val cambian = episodiosQueCambia(_estado.value, episodio, opcion, ahora())
        if (cambian.isEmpty()) return
        val visto = opcion == OpcionEpisodio.MARCAR_VISTO || opcion == OpcionEpisodio.MARCAR_TEMPORADA
        val sabido = _estado.value.vistosSabidos
        if (!visto) terminadosAqui.removeAll(cambian.mapTo(HashSet()) { it.temporada to it.numero })
        viewModelScope.launch { acciones.poner(titulo, cambian, visto, sabido) }
    }

    private fun aMediasVigente() = aMedias?.takeIf { (episodio, _) ->
        val en = pausadoEn
        episodio !in terminadosAqui && (en == null || marcasAqui.none { it.visto && PausaSuperada.es(episodio, en, it.temporada to it.numero, it.en) })
    }

    private fun ponerEnCurso(titulo: Titulo) {
        val nuevo = aMediasVigente()
        _estado.update { it.copy(enCurso = nuevo?.first, progreso = nuevo?.second, duracionEnCurso = it.duracionEnCurso.takeIf { _ -> it.enCurso == nuevo?.first }) }
        medirEnCurso(titulo, nuevo?.first)
    }

    /** Lo que dura el episodio a medias, de TMDB como la lista; si mientras llega cambia el episodio, no se apunta. */
    private fun medirEnCurso(titulo: Titulo, enCurso: Pair<Int, Int>?) {
        val (temporada, numero) = enCurso ?: return
        viewModelScope.launch {
            val minutos = repositorio.duracion(titulo, temporada, numero) ?: return@launch
            _estado.update { if (it.enCurso == enCurso) it.copy(duracionEnCurso = minutos) else it }
        }
    }

    /** La pausa de esta serie en Inicio (lo guardado en Room), como la numera la tele, con su progreso y si cuenta como empezada. */
    private suspend fun enCurso(titulo: Titulo): Pausa? {
        val enCurso = inicio().firstOrNull()?.enCurso?.firstOrNull { it.titulo.clave == titulo.clave } ?: return null
        return enLaTele(titulo, enCurso)?.let { Pausa(it, enCurso.empezado(), enCurso.pausadoEn) }
    }

    private class Pausa(val enTele: Pair<Pair<Int, Int>, Float>, val empezado: Boolean, val en: Instant)

    private suspend fun enLaTele(titulo: Titulo, enCurso: EnCurso): Pair<Pair<Int, Int>, Float>? {
        val episodio = enCurso.episodio ?: return null
        return repositorio.enLaTele(titulo, episodio)?.let { (it.temporada to it.numero) to enCurso.progreso }
    }

    /** La temporada del que va detrás de [terminado] en [lista]; si es el último o el siguiente no se ha emitido, la suya. Null si no está. */
    private fun temporadaTras(terminado: TerminadoAqui, lista: List<EpisodioTele>): Int? {
        val donde = lista.indexOfFirst { it.temporada == terminado.temporada && it.numero == terminado.numero }.takeIf { it >= 0 } ?: return null
        return (lista.getOrNull(donde + 1)?.takeIf { it.emision?.isAfter(ahora()) != true } ?: lista[donde]).temporada
    }

    /** La temporada (de la tele) del siguiente episodio de esta serie, si Inicio lo ha encontrado para lo visto ahora. */
    private suspend fun siguiente(titulo: Titulo): Int? {
        val vistos = inicio().firstOrNull()?.vistoHasta.orEmpty().filter { it.titulo.clave == titulo.clave }
        val encontrados = encontrados.porVisto.value
        return vistos.firstNotNullOfOrNull { encontrados[titulo.clave to it.episodio] }?.episodio?.temporada
    }

    private fun traducir(temporada: Int) {
        val titulo = serie ?: return
        // Ya traducida, o pedida y sin respuesta aún (ir y volver a la temporada no la pide otra vez).
        val clave = temporada to RegionEnUso.actual
        traducidas[clave]?.let { return ponerNombres(temporada, it) }
        if (!traduciendo.add(clave)) return
        viewModelScope.launch {
            val conNombres = try {
                enUnaRegion(clave.second) { repositorio.enCastellano(titulo, temporada, todos.filter { it.temporada == temporada }) }
            } finally {
                traduciendo.remove(clave)
            }
            traducidas[clave] = conNombres
            // Si entretanto ha cambiado la región, esta respuesta es de la otra.
            if (clave.second == RegionEnUso.actual) ponerNombres(temporada, conNombres)
        }
    }

    private fun ponerNombres(temporada: Int, conNombres: List<EpisodioTele>) = _estado.update { actual ->
        actual.copy(
            episodios = if (actual.temporada == temporada) conNombres else actual.episodios,
            deLaSerie = if (actual.deLaSerie.firstOrNull()?.temporada == temporada) conNombres else actual.deLaSerie,
            // El elegido, con su nombre si es de esta temporada.
            elegido = actual.elegido?.let { elegido -> conNombres.firstOrNull { it.mismo(elegido) } ?: elegido },
        )
    }

    /** Los de [temporada], ya con sus nombres si se han pedido. */
    private fun deTemporada(temporada: Int) = traducidas[temporada to RegionEnUso.actual] ?: todos.filter { it.temporada == temporada }

    private fun EpisodioTele?.mismo(otro: EpisodioTele) = this != null && temporada == otro.temporada && numero == otro.numero
}
