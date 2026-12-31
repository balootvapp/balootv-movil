package app.balootv.movil.ui.ficha

import app.balootv.cerebro.inicio.SeriesSinSeguir
import app.balootv.movil.ui.componentes.avisoSeguir
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.Job
import app.balootv.cerebro.idioma.RegionEnUso
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import dagger.hilt.android.lifecycle.HiltViewModel
import app.balootv.movil.EstadoForzado
import app.balootv.movil.datos.ApuntadoDao
import app.balootv.movil.datos.aDominio
import app.balootv.movil.dominio.AccionTitulo
import app.balootv.movil.dominio.AccionesLista
import app.balootv.movil.dominio.AccionesTitulo
import app.balootv.movil.dominio.EnCurso
import app.balootv.movil.dominio.Apuntado
import app.balootv.movil.dominio.EstadoApuntado
import app.balootv.movil.dominio.Guardado
import app.balootv.movil.dominio.Ids
import app.balootv.movil.dominio.Pendiente
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.dominio.Poscreditos
import app.balootv.movil.dominio.Saga
import app.balootv.movil.dominio.Sagas
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.dominio.aunNoLeida
import app.balootv.movil.tmdb.ColeccionTmdb
import app.balootv.movil.tmdb.RepositorioPoscreditos
import app.balootv.movil.tmdb.RepositorioSagas
import app.balootv.movil.tmdb.RepositorioTitulos
import app.balootv.movil.dominio.Servicio
import app.balootv.movil.trakt.EstadoCuenta
import app.balootv.movil.trakt.ColaEscrituras
import app.balootv.movil.trakt.RepositorioIdeas
import app.balootv.movil.trakt.RepositorioTrakt
import app.balootv.movil.ui.Ruta
import app.balootv.movil.episodios.RepositorioNotas
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZoneId
import javax.inject.Inject

sealed interface EstadoFicha {
    data object Cargando : EstadoFicha

    /**
     * La ficha de TMDB con lo que se sabe de ella en la lista: [apuntado] es lo apuntado en el móvil si sigue pendiente;
     * [enPendientes], si está en Mi lista; [aviso], por qué no se puede apuntar ni quitar (sin Trakt o con la sesión
     * caducada).
     */
    data class Datos(
        val titulo: Titulo,
        val apuntado: Apuntado?,
        val enPendientes: Boolean,
        val aviso: AvisoTrakt? = null,
        val enCurso: EnCurso? = null,
    ) : EstadoFicha

    /** TMDB no ha dado la ficha y no estaba en la caché (sin red o un id que no existe: TMDB no distingue aquí). */
    data class Error(val escrito: Escrito) : EstadoFicha {
        val mensaje: String get() = escrito.texto
    }
}

enum class AvisoTrakt { SIN_VINCULAR, CADUCADA }

/**
 * La ficha de un título. La ficha sale de la caché de TMDB (7 días); si está en Mi lista, de lo
 * guardado de Trakt y de lo apuntado en el móvil, unidos por `Titulo.clave` como en Mi lista: lo visto o quitado en el
 * móvil manda sobre lo que Trakt aún tenga mientras su baja espera en la cola, y lo apuntado aquí está en Mi lista hasta
 * que una lectura de Trakt posterior diga lo contrario. Tras apuntar, [apuntada] enciende el aviso.
 */
@HiltViewModel
class FichaViewModel(
    private val tipo: Tipo,
    private val tmdbId: Int,
    private val titulos: RepositorioTitulos,
    repo: RepositorioTrakt,
    apuntados: ApuntadoDao,
    private val acciones: AccionesLista,
    cola: ColaEscrituras,
    private val almacen: EstadoCuenta,
    private val reloj: Reloj,
    estadoForzado: EstadoForzado,
    private val sagas: RepositorioSagas,
    private val ideas: RepositorioIdeas,
    private val palabrasClave: RepositorioPoscreditos,
    private val notas: RepositorioNotas,
    private val accionesTitulo: AccionesTitulo,
    /** Lo que toca en el sitio del título al momento; sin logotipos (las pruebas), su nombre. */
    logoInicial: LogoFicha = LogoFicha.Texto,
    /** Lo que toca después; recibe cómo esperar a que la ficha se vea ([LogosDeFicha.de]). */
    logoDe: (alVerse: suspend () -> Unit) -> Flow<LogoFicha> = { flowOf(LogoFicha.Texto) },
    private val sinSeguir: SeriesSinSeguir? = null,
) : ViewModel() {

    @Inject constructor(
        guardado: SavedStateHandle,
        titulos: RepositorioTitulos,
        repo: RepositorioTrakt,
        apuntados: ApuntadoDao,
        acciones: AccionesLista,
        cola: ColaEscrituras,
        almacen: EstadoCuenta,
        reloj: Reloj,
        estadoForzado: EstadoForzado,
        sagas: RepositorioSagas,
        ideas: RepositorioIdeas,
        palabrasClave: RepositorioPoscreditos,
        notas: RepositorioNotas,
        accionesTitulo: AccionesTitulo,
        logos: LogosDeFicha,
        sinSeguir: SeriesSinSeguir,
    ) : this(
        guardado.toRoute<Ruta.Ficha>(), titulos, repo, apuntados, acciones, cola, almacen, reloj, estadoForzado, sagas, ideas, palabrasClave, notas,
        accionesTitulo, logos, sinSeguir,
    )

    private constructor(
        ruta: Ruta.Ficha, titulos: RepositorioTitulos, repo: RepositorioTrakt, apuntados: ApuntadoDao, acciones: AccionesLista, cola: ColaEscrituras,
        almacen: EstadoCuenta, reloj: Reloj, estadoForzado: EstadoForzado, sagas: RepositorioSagas, ideas: RepositorioIdeas,
        palabrasClave: RepositorioPoscreditos, notas: RepositorioNotas, accionesTitulo: AccionesTitulo, logos: LogosDeFicha,
        sinSeguir: SeriesSinSeguir, tipo: Tipo = Tipo.entries.first { it.tmdb == ruta.tipo },
    ) : this(
        tipo, ruta.tmdbId, titulos, repo, apuntados, acciones, cola, almacen, reloj, estadoForzado, sagas, ideas, palabrasClave, notas, accionesTitulo,
        logos.inicial(tipo, ruta.tmdbId), { alVerse -> logos.de(tipo, ruta.tmdbId, alVerse) }, sinSeguir,
    )

    /** Si es una serie que se ha dejado de seguir: la ficha ofrece volver a seguirla. */
    val noSigue: StateFlow<Boolean> = (sinSeguir?.numeros?.takeIf { tipo == Tipo.SERIE }?.map { tmdbId in it } ?: flowOf(false))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _avisos = MutableSharedFlow<String>(extraBufferCapacity = 2)

    /** Lo que ha pasado al volver a seguirla. */
    val avisos: SharedFlow<String> = _avisos.asSharedFlow()

    fun volverASeguir() = conTitulo { _avisos.emit(avisoSeguir(it.titulo, seguir = true, bien = accionesTitulo.seguir(it, seguir = true))) }

    private val _poscreditos = MutableStateFlow<Escrito?>(null)

    /** «Escena poscréditos» y sus variantes (C6), solo en películas; null mientras llega, sin escena o si TMDB falla. */
    val poscreditos: StateFlow<Escrito?> = _poscreditos.asStateFlow()

    private val _nota = MutableStateFlow<Float?>(null)

    /** La nota de IMDb (de Cinemeta, como la tele); null mientras llega, sin nota o si Cinemeta falla. */
    val nota: StateFlow<Float?> = _nota.asStateFlow()

    /** La colección de TMDB de la película: null mientras llega, si no tiene o si TMDB falla. Las series no la piden. */
    private val coleccion = MutableStateFlow<ColeccionTmdb?>(null)

    /**
     * La fila de la saga (C5). Vista es lo de Trakt (lo guardado de Ideas y lo último de Inicio), salvo lo marcado o
     * desmarcado en el móvil que aún no ha subido, que manda, como en la hoja de acciones.
     */
    val saga: StateFlow<Saga?> = combine(coleccion, ideas.vistos(), cola.vistoPorSubir(), repo.inicio()) { coleccion, vistos, porSubir, inicio ->
        coleccion ?: return@combine null
        val ultimos = inicio?.ultimos.orEmpty().mapTo(HashSet()) { it.titulo.clave }
        val vistas = coleccion.partes.mapNotNullTo(HashSet()) { parte ->
            val clave = parte.titulo.clave
            parte.titulo.ids.tmdb?.takeIf { porSubir[clave] ?: (clave in vistos || clave in ultimos) }
        }
        Sagas.componer(coleccion.nombre, coleccion.partes, vistas, reloj.ahora().atZone(ZONA).toLocalDate())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val forzado = estadoForzado.valor

    /** La ficha pedida: null mientras llega; [Resultado.titulo] null si TMDB no la dio. */
    private val ficha = MutableStateFlow<Resultado?>(null)

    /** Cuántas veces se ha vuelto a buscar el logotipo: una por cada «Reintentar» tras el error. */
    private val busquedas = MutableStateFlow(0)

    private val _apuntada = MutableStateFlow(false)

    /** Tras apuntar, true mientras haya que enseñar el aviso «Apuntada en Mi lista». */
    val apuntada: StateFlow<Boolean> = _apuntada.asStateFlow()

    private val _noApuntada = MutableStateFlow(false)

    /** Tras tocar «Apuntar» algo que la cuenta no deja apuntar (con SIMKL, lo ya visto): true mientras se dice. */
    val noApuntada: StateFlow<Boolean> = _noApuntada.asStateFlow()

    private val clave = Titulo(tipo, Ids(tmdbId), "").clave

    private val lista = combine(
        repo.pendientes(), apuntados.todas(), repo.listasGuardadas(), cola.clavesPorSubir(),
    ) { pendientes, locales, guardado, porSubir ->
        DeLista(
            pendientes.firstOrNull { it.titulo.clave == clave },
            // La más reciente del título manda, como en Mi lista.
            locales.map { it.aDominio() }.filter { it.clave == clave }.maxByOrNull { it.fecha },
            guardado,
            sinSubir = clave in porSubir,
        )
    }

    private val aviso = combine(almacen.servicio, almacen.caducada) { sesion, caducada ->
        when {
            forzado == "sintrakt" || sesion == null -> AvisoTrakt.SIN_VINCULAR
            caducada -> AvisoTrakt.CADUCADA
            else -> null
        }
    }

    /** Lo de este título en Seguir viendo, para «termina a las»; sin Inicio guardado, nada (la ficha no lo espera). */
    private val enCurso = repo.inicio()
        .map { inicio -> inicio?.enCurso.orEmpty().firstOrNull { it.titulo.clave == clave } }
        .onStart { emit(null) }

    val estado: StateFlow<EstadoFicha> = when (forzado) {
        "cargando" -> flowOf(EstadoFicha.Cargando)
        "error" -> flowOf(EstadoFicha.Error(ERROR))
        else -> combine(ficha, lista, aviso, enCurso) { ficha, lista, aviso, enCurso ->
            when {
                ficha == null -> EstadoFicha.Cargando
                ficha.titulo == null -> EstadoFicha.Error(ERROR)
                else -> datos(ficha.titulo, lista, aviso).copy(enCurso = enCurso)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoFicha.Cargando)

    /**
     * El sitio del título: su logotipo o, si no lo tiene o no llega a tiempo, su nombre. Se busca desde que se abre la
     * ficha, sin esperar a que haya quien mire, y el plazo cuenta desde que la ficha tiene qué enseñar: con el error y
     * «Reintentar» a la vista no hay título, así que el nombre aún no lo ha visto nadie y el logotipo se busca otra vez
     * con cada reintento ([busquedas]).
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val logo: StateFlow<LogoFicha> = (
        if (forzado == null) busquedas.flatMapLatest { logoDe { ficha.first { it?.titulo != null } } } else flowOf(LogoFicha.Texto)
        ).stateIn(viewModelScope, SharingStarted.Eagerly, if (forzado == null) logoInicial else LogoFicha.Texto)

    /** Lo que se está pidiendo para esta ficha: al cambiar de región se corta y no llega nada de la otra. */
    private val cargas = mutableListOf<Job>()

    init {
        if (forzado != "cargando" && forzado != "error") {
            reintentar()
            viewModelScope.launch { RegionEnUso.flujo.drop(1).collect { otraRegion() } }
        }
    }

    /** La misma ficha en la región nueva, con su saga y su logotipo. La nota y la escena poscréditos no cambian. */
    private fun otraRegion() {
        cargas.forEach { it.cancel() }
        cargas.clear()
        ficha.value = null
        coleccion.value = null
        busquedas.update { it + 1 }
        reintentar()
    }

    /** Pide la ficha a TMDB (o a la caché) y, en una película, su saga y su escena poscréditos si aún no las tiene. */
    fun reintentar() {
        // Tras el error no se ha visto ni el nombre: lo que se decidió sin red para el sitio del título no vale.
        if (ficha.value.let { it != null && it.titulo == null }) busquedas.update { it + 1 }
        ficha.value = null
        cargas.removeAll { it.isCompleted }
        cargas += viewModelScope.launch {
            val titulo = titulos.ficha(tipo, tmdbId)
            // El vacío de las capturas: la ficha con lo poco que se sabe sin TMDB.
            ficha.value = Resultado(if (forzado == "vacio") titulo?.let { Titulo.minimo(it.tipo, it.ids, it.titulo, it.anio) } else titulo)
            if (titulo != null && _nota.value == null && forzado != "vacio") _nota.value = notas.imdb(titulo)
        }
        if (tipo == Tipo.PELICULA && coleccion.value == null && forzado != "vacio") {
            cargas += viewModelScope.launch {
                val encontrada = sagas.coleccion(tmdbId)
                coleccion.value = encontrada
                if (encontrada != null && encontrada.partes.size >= 2) refrescarVistos()
            }
        }
        if (tipo == Tipo.PELICULA && _poscreditos.value == null && forzado != "vacio") {
            cargas += viewModelScope.launch { _poscreditos.value = palabrasClave.palabras(tmdbId)?.takeIf { Poscreditos.texto(it) != null }?.let { p -> Escrito { Poscreditos.texto(p).orEmpty() } } }
        }
    }

    /**
     * Lo visto de la saga sale de lo guardado de Ideas, que solo se refresca al abrir Ideas: si es de otro día (o no
     * hay nada), se pide una vez, como la tele, que lo lee de Trakt. Sin red o con un fallo, se queda lo guardado.
     */
    private suspend fun refrescarVistos() {
        // Lo visto de la saga es de Trakt (Ideas): con SIMKL, como sin cuenta.
        if (almacen.servicio.first() != Servicio.TRAKT || almacen.caducada.first()) return
        try {
            ideas.refrescarSiToca()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    fun marcarVisto() = conTitulo { acciones.marcarVisto(it) }

    /**
     * El botón «Visto» es de ida y vuelta, por la misma vía que la pulsación larga y con su cola. En una película, sin
     * marcar la marca (y la anota en las ideas del Inicio, que dejan de mostrarla) y ya [vista] la saca del historial. En una serie, [vista] es vista entera: sin
     * marcar, marca vistos todos sus episodios emitidos (y pasa a «Vista»); vista, quita todo lo visto de ella. Lo de
     * la serie lo pregunta antes la pantalla ([preguntaBotonVisto]).
     */
    fun alternarVisto(vista: Boolean) {
        conTitulo {
            // Sin id de TMDB no hay nada que subir: solo sale de las listas del móvil.
            if (it.tipo == Tipo.PELICULA && !vista && it.ids.tmdb == null) return@conTitulo acciones.marcarVisto(it)
            accionesTitulo.aplicar(
                it,
                when {
                    it.tipo == Tipo.PELICULA && !vista -> AccionTitulo.MarcarVista
                    it.tipo == Tipo.PELICULA -> AccionTitulo.MarcarNoVista
                    vista -> AccionTitulo.MarcarSerieNoVista
                    else -> AccionTitulo.MarcarSerie
                },
            )
        }
    }

    fun quitar() = conTitulo { acciones.quitar(it) }

    /** Apunta el título en Mi lista; si la cuenta no lo admite, no se apunta y se dice ([noApuntada]). */
    fun apuntar() {
        conTitulo {
            if (acciones.apuntar(it)) _apuntada.value = true else _noApuntada.value = true
        }
    }

    /** El aviso de [apuntada] o de [noApuntada] ya se ha enseñado. */
    fun olvidarApuntada() {
        _apuntada.value = false
        _noApuntada.value = false
    }

    private fun conTitulo(accion: suspend (Titulo) -> Unit) {
        val titulo = ficha.value?.titulo ?: return
        viewModelScope.launch { accion(titulo) }
    }

    private fun datos(titulo: Titulo, lista: DeLista, aviso: AvisoTrakt?): EstadoFicha.Datos {
        val pendiente = lista.local?.takeIf { it.estado == EstadoApuntado.PENDIENTE }
        // Vista o quitada en el móvil: fuera, aunque Trakt aún la tenga, mientras su baja espera en la cola.
        val oculta = lista.local != null && pendiente == null
        val apuntadaAqui = pendiente != null && pendiente.aunNoLeida(lista.guardado, lista.sinSubir)
        val enSeguimiento = lista.pendiente != null && !(oculta && lista.sinSubir)
        return EstadoFicha.Datos(
            titulo = titulo,
            apuntado = pendiente,
            enPendientes = enSeguimiento || apuntadaAqui,
            aviso = aviso,
        )
    }

    private data class Resultado(val titulo: Titulo?)

    private data class DeLista(
        val pendiente: Pendiente?,
        val local: Apuntado?,
        val guardado: Guardado?,
        val sinSubir: Boolean,
    )

    private companion object {
        val ERROR = Escrito { Frases.ficha.sinLeer }
        val ZONA: ZoneId get() = RegionEnUso.actual.zona
    }
}
