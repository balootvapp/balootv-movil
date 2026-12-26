package app.balootv.movil.ui.ficha

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import app.balootv.movil.dominio.EnCurso
import app.balootv.movil.dominio.EpisodioTele
import app.balootv.movil.dominio.Inicio
import app.balootv.movil.dominio.RecienVisto
import app.balootv.movil.dominio.RecienVistos
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.episodios.RepositorioEpisodios
import app.balootv.movil.tmdb.RepositorioTitulos
import app.balootv.movil.trakt.RepositorioTrakt
import app.balootv.movil.trakt.SiguientesEncontrados
import app.balootv.movil.ui.Ruta
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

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
    val elegido: EpisodioTele? = null,
    val enCurso: Pair<Int, Int>? = null,
    val progreso: Float? = null,
    val vistos: Set<Pair<Int, Int>> = emptySet(),
    /** Lo que dura [enCurso] según TMDB, para «termina a las»; null mientras no se sabe. */
    val duracionEnCurso: Int? = null,
)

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
) : ViewModel() {

    @Inject constructor(
        guardado: SavedStateHandle,
        titulos: RepositorioTitulos,
        repositorio: RepositorioEpisodios,
        trakt: RepositorioTrakt,
        encontrados: SiguientesEncontrados,
        recien: RecienVistos,
    ) : this(
        guardado.toRoute<Ruta.Ficha>().let { ruta -> Tipo.entries.first { it.tmdb == ruta.tipo } },
        guardado.toRoute<Ruta.Ficha>().tmdbId,
        titulos, repositorio, trakt::inicio, encontrados,
        guardado.toRoute<Ruta.Ficha>().let { r -> r.temporada?.let { t -> r.episodio?.let { t to it } } },
        recien.puntos,
    )

    private val _estado = MutableStateFlow(EstadoEpisodios(carga = if (tipo == Tipo.SERIE) CargaEpisodios.CARGANDO else CargaEpisodios.NADA))
    val estado: StateFlow<EstadoEpisodios> = _estado.asStateFlow()

    private var serie: Titulo? = null
    private var todos: List<EpisodioTele> = emptyList()

    /** Los terminados aquí desde que se abrió la ficha, como los numera la tele: se suman a lo que diga la cuenta. */
    private val terminadosAqui = mutableSetOf<Pair<Int, Int>>()

    /** Los que la cuenta da por vistos, aparte: uno de [terminadosAqui] puede dejar de estarlo y estos no. */
    private var vistosEnCuenta: Set<Pair<Int, Int>> = emptySet()

    /** Las temporadas ya puestas en castellano, para no volver a pedirlas al ir y venir. */
    private val traducidas = mutableMapOf<Int, List<EpisodioTele>>()

    /** Las que se están poniendo en castellano ahora. */
    private val traduciendo = mutableSetOf<Int>()

    init {
        if (tipo == Tipo.SERIE) cargar()
    }

    fun reintentar() {
        if (tipo == Tipo.SERIE) cargar()
    }

    fun elegirTemporada(temporada: Int) {
        _estado.update { it.copy(temporada = temporada, episodios = traducidas[temporada] ?: deTemporada(temporada)) }
        traducir(temporada)
    }

    /** Tocar el elegido otra vez lo suelta: el botón vuelve a poner el que toca. */
    fun elegir(episodio: EpisodioTele) {
        _estado.update { it.copy(elegido = if (it.elegido.mismo(episodio)) null else episodio) }
    }

    private fun cargar() {
        _estado.update { it.copy(carga = CargaEpisodios.CARGANDO) }
        viewModelScope.launch {
            val titulo = titulos.ficha(tipo, tmdbId)
            val lista = titulo?.let { repositorio.episodios(it) }
            if (titulo == null || lista == null) {
                _estado.update { it.copy(carga = CargaEpisodios.ERROR) }
                return@launch
            }
            serie = titulo
            todos = lista
            val temporadas = lista.map { it.temporada }.distinct()
            val pausa = enCurso(titulo)
            // Una pausa casi a cero (o casi al final) no es «a medias»: es el que toca, sin barra, como en «Seguir viendo».
            val aMedias = pausa?.takeIf { it.empezado }?.enTele?.takeIf { (episodio, _) -> episodio.first in temporadas }
            val enCurso = aMedias?.first
            // Pedido un episodio (de «Episodios de esta semana»), se abre en él y queda elegido; si la lista no lo tiene, como siempre.
            val pedido = abrirEn?.let { (t, n) -> lista.firstOrNull { it.temporada == t && it.numero == n } }
            val temporada = pedido?.temporada ?: abrirEn?.first?.takeIf { it in temporadas }
                ?: enCurso?.first ?: pausa?.enTele?.first?.first?.takeIf { it in temporadas }
                ?: siguiente(titulo)?.takeIf { it in temporadas } ?: temporadas.first()
            _estado.update {
                it.copy(
                    carga = CargaEpisodios.LISTO, temporadas = temporadas, anios = aniosTemporada(lista), temporada = temporada,
                    episodios = deTemporada(temporada), enCurso = enCurso, progreso = aMedias?.second, elegido = pedido ?: it.elegido,
                )
            }
            traducir(temporada)
            medirEnCurso(titulo, enCurso)
            // Aparte: la lista no espera a la cuenta, y si falla no hay ✓. Se pregunta otra vez cuando Inicio dice que
            // de esta serie se ha visto otro episodio (al volver del reproductor con uno terminado).
            launch {
                inicio().map { it?.vistoHasta.orEmpty().filter { v -> v.titulo.clave == titulo.clave }.map { v -> v.episodio.temporada to v.episodio.numero } }
                    .distinctUntilChanged()
                    .collect {
                        repositorio.vistos(titulo)?.let { vistos ->
                            vistosEnCuenta = vistos
                            _estado.update { it.copy(vistos = vistosEnCuenta + terminadosAqui) }
                        }
                    }
            }
            // Al volver del reproductor con un episodio terminado, su ✓ sale ya: lo guardado de la cuenta no lo trae
            // hasta que Inicio se refresca, y con la ficha delante nadie lo refresca. Vale el punto tal como se anota al
            // salir, que va como lo numera la tele; después se completa con la numeración de la cuenta (mismo instante)
            // y eso ya no se mira. Lo anotado antes de abrir la ficha tampoco: puede estar ya completado.
            // «Terminado» lo anota cualquier aviso pasado el umbral, también una pausa: si después llega un punto del
            // mismo episodio más atrás (se retrocedió y se salió), la cuenta no lo da por visto y aquí pierde su ✓.
            launch {
                val deAntes = recien.value[titulo.clave]?.en
                recien.map { it[titulo.clave]?.takeIf { r -> r.en != deAntes } }.distinctUntilChangedBy { it?.en }.collect { r ->
                    val episodio = r?.episodio?.let { it.temporada to it.numero } ?: return@collect
                    if (r.terminado) terminadosAqui += episodio else if (!terminadosAqui.remove(episodio)) return@collect
                    _estado.update { it.copy(vistos = vistosEnCuenta + terminadosAqui) }
                }
            }
            // Al volver del reproductor, el episodio a medias y su barra son los nuevos; la temporada abierta no cambia.
            launch {
                inicio().map { it?.enCurso?.firstOrNull { e -> e.titulo.clave == titulo.clave } }.distinctUntilChanged().drop(1).collect { e ->
                    val nuevo = e?.takeIf { it.empezado() }?.let { enLaTele(titulo, it) }?.takeIf { (episodio, _) -> episodio.first in temporadas }
                    _estado.update { it.copy(enCurso = nuevo?.first, progreso = nuevo?.second, duracionEnCurso = it.duracionEnCurso.takeIf { _ -> it.enCurso == nuevo?.first }) }
                    medirEnCurso(titulo, nuevo?.first)
                }
            }
        }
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
        return enLaTele(titulo, enCurso)?.let { Pausa(it, enCurso.empezado()) }
    }

    private class Pausa(val enTele: Pair<Pair<Int, Int>, Float>, val empezado: Boolean)

    private suspend fun enLaTele(titulo: Titulo, enCurso: EnCurso): Pair<Pair<Int, Int>, Float>? {
        val episodio = enCurso.episodio ?: return null
        return repositorio.enLaTele(titulo, episodio)?.let { (it.temporada to it.numero) to enCurso.progreso }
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
        if (temporada in traducidas || !traduciendo.add(temporada)) return
        viewModelScope.launch {
            val enCastellano = try {
                repositorio.enCastellano(titulo, temporada, deTemporada(temporada))
            } finally {
                traduciendo.remove(temporada)
            }
            traducidas[temporada] = enCastellano
            _estado.update { actual ->
                actual.copy(
                    episodios = if (actual.temporada == temporada) enCastellano else actual.episodios,
                    // El elegido, con su nombre en castellano si es de esta temporada.
                    elegido = actual.elegido?.let { elegido -> enCastellano.firstOrNull { it.mismo(elegido) } ?: elegido },
                )
            }
        }
    }

    private fun deTemporada(temporada: Int) = todos.filter { it.temporada == temporada }

    private fun EpisodioTele?.mismo(otro: EpisodioTele) = this != null && temporada == otro.temporada && numero == otro.numero
}
