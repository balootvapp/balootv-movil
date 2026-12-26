package app.balootv.movil.reproductor

import app.balootv.cerebro.addons.FallosFuentes
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.text.CueGroup
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlaybackException
import app.balootv.cerebro.reproduccion.AjusteImagen
import app.balootv.cerebro.reproduccion.DesfaseSubtitulos
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import app.balootv.cerebro.Busqueda
import app.balootv.cerebro.Hallazgo
import app.balootv.cerebro.MotorFuentes
import app.balootv.cerebro.fuentes.AudioDelAnime
import app.balootv.cerebro.fuentes.CalidadAutomatica
import app.balootv.cerebro.fuentes.Candidato
import app.balootv.cerebro.fuentes.Eleccion
import app.balootv.cerebro.fuentes.AvisoIdioma
import app.balootv.cerebro.fuentes.ComprobacionesIdioma
import app.balootv.cerebro.fuentes.Comprobado
import app.balootv.cerebro.fuentes.LineasFuente
import app.balootv.cerebro.fuentes.mostrables
import app.balootv.cerebro.fuentes.Preferencias
import app.balootv.cerebro.fuentes.Puntuado
import app.balootv.cerebro.fuentes.Exceso
import app.balootv.cerebro.fuentes.Hdr
import app.balootv.cerebro.fuentes.IntentosFuente
import app.balootv.cerebro.fuentes.AlmacenListaNegra
import app.balootv.cerebro.fuentes.HuellaEnlace
import app.balootv.cerebro.fuentes.ListaNegraFuentes
import app.balootv.cerebro.fuentes.MotivoDescarte
import app.balootv.cerebro.fuentes.TextoSinEleccion
import app.balootv.cerebro.reproduccion.Avance
import app.balootv.cerebro.reproduccion.ClienteIntroDb
import app.balootv.cerebro.reproduccion.ClienteSubtitulos
import app.balootv.cerebro.reproduccion.CuentaSiguiente
import app.balootv.cerebro.reproduccion.EleccionPistas
import app.balootv.cerebro.reproduccion.EtiquetaPista
import app.balootv.cerebro.reproduccion.LecturaEnVivo
import app.balootv.cerebro.reproduccion.ListaSubtitulos
import app.balootv.cerebro.reproduccion.Oferta
import app.balootv.cerebro.reproduccion.OpcionesSubtitulos
import app.balootv.cerebro.reproduccion.Pista
import app.balootv.cerebro.reproduccion.Saltos
import app.balootv.cerebro.reproduccion.SaltosAnime
import app.balootv.cerebro.reproduccion.SaltosDelVideo
import app.balootv.cerebro.reproduccion.SubtituloExterno
import app.balootv.cerebro.reproduccion.Subtitulos
import app.balootv.cerebro.reproduccion.SubtitulosCastellano
import app.balootv.cerebro.reproduccion.Variante
import app.balootv.cerebro.reproduccion.SubtitulosDeFuera
import app.balootv.cerebro.reproduccion.VisibilidadSalto
import app.balootv.cerebro.reproduccion.VistoDeVerdad
import app.balootv.cerebro.servicio.Resolucion
import app.balootv.movil.tmdb.DatosFuentes
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import java.io.File
import app.balootv.movil.preferencias.AlmacenPreferencias
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Named

/** En qué está el reproductor. */
sealed interface Fase {
    data object Buscando : Fase
    data object Preparando : Fase
    data object Reproduciendo : Fase
    /**
     * [causa] en llano; [cambiar]: hay otras fuentes que probar; [irAFuentes]: puede faltar una fuente con castellano,
     * y se ofrece ir a Ajustes › Fuentes.
     */
    data class Fallo(val causa: String, val cambiar: Boolean, val irAFuentes: Boolean = false) : Fase
}

/** Una opción de la hoja de audio o de subtítulos. */
data class Opcion(
    val clave: String,
    val texto: String,
    val elegida: Boolean,
    /** De dónde sale un subtítulo («Vídeo» o el nombre de su fuente); se ve apagado en la misma fila. */
    val origen: String? = null,
)

data class EstadoReproductor(
    val titulo: String,
    val subtitulo: String?,
    val fondo: String?,
    val fase: Fase = Fase.Buscando,
    val reproduciendo: Boolean = false,
    val cargando: Boolean = true,
    val posicionMs: Long = 0,
    val duracionMs: Long = 0,
    val bufferMs: Long = 0,
    val audios: List<Opcion> = emptyList(),
    val subtitulos: List<Opcion> = emptyList(),
    val oferta: Oferta = Oferta.Ninguna,
    /** Si [oferta] se ve: el botón de saltar se va solo a los 10 s y vuelve con los controles ([VisibilidadSalto]). */
    val ofertaVisible: Boolean = false,
    /** La línea de la fuente que suena («4K HDR10 · Castellano AC-3»). */
    val fuente: String? = null,
    /** Las fuentes para «Cambiar enlace», sin repetir la misma publicación. */
    val fuentes: List<Puntuado> = emptyList(),
    /** Con el enlace elegido en la ficha, la lista se busca aparte: mientras llega, «Cambiar enlace» ya se puede abrir. */
    val buscandoFuentes: Boolean = false,
    /** Esa lista no llegó (sin red, fuentes caídas): «Cambiar enlace» sigue y su hoja deja reintentar. */
    val listaFallida: Boolean = false,
    /** La fuente que eligió la app resultó no traer castellano y no queda otra segura: sigue, pero se dice. */
    val avisoIdioma: String? = null,
    /** La URL del addon de la que suena, para marcarla en «Cambiar enlace». */
    val urlFuente: String? = null,
    /** La URL de la que pondría sola la app: arriba en «Cambiar enlace», aunque suene otra. */
    val recomendada: String? = null,
    /** El audio de verdad de la que suena («Castellano AC-3»), para su fila en «Cambiar enlace». */
    val audioFuente: String? = null,
    /** El grupo de publicación con el que se vio el episodio anterior (`PeticionReproduccion.grupoDelAnterior`). */
    val grupoAnterior: String? = null,
    /** Hay más de un servicio: cada fila de «Cambiar enlace» dice el suyo. */
    val variosServicios: Boolean = false,
    val anime: Boolean = false,
    /** El nombre del servicio en uso, para «En TorBox» / «Aún no está en Real-Debrid». */
    val servicio: String = "TorBox",
    /** Sin castellano: la versión original en caché que se puede ofrecer (con subtítulos en castellano). */
    val vose: List<Puntuado> = emptyList(),
    /** Los subtítulos a mano: positivo, más tarde; negativo, antes (`DesfaseSubtitulos`). */
    val desfaseSubtitulosMs: Long = 0,
    /** Cómo llena la imagen la pantalla (`AjusteImagen`); el último elegido, para todo lo que se vea. */
    val ajusteImagen: AjusteImagen = AjusteImagen.AJUSTAR,
    /** Cuántas veces se ha pasado de episodio: las hojas abiertas se cierran al cambiar (`PanelAbierto`). */
    val cambiosEpisodio: Int = 0,
    /** Una línea que se quita sola («Enlace descartado»). */
    val aviso: String? = null,
    /** Se puede descartar el enlace que suena («No es este título», «No está en castellano»): no es una descarga. */
    val descartable: Boolean = false,
)

/**
 * La reproducción de una [PeticionReproduccion]: busca la fuente con el motor de `:cerebro` si no viene elegida, la
 * resuelve en el servicio, la reproduce con el motor de la tele (los AAR de `app/libs`), pone el audio en castellano y
 * sus subtítulos, ofrece saltar la intro y el siguiente episodio, y cuenta el progreso a [Seguimiento].
 */
/** Donde se guardan los subtítulos de fuera ya leídos; se vacía al arrancar la app (`BalooTVMovil`). */
fun carpetaSubtitulos(contexto: android.content.Context): File = File(contexto.cacheDir, "subtitulos")

@OptIn(UnstableApi::class)
@HiltViewModel
class ReproductorViewModel @Inject constructor(
    @ApplicationContext private val contexto: Context,
    private val estadoGuardado: SavedStateHandle,
    private val motor: MotorFuentes,
    private val datosFuentes: DatosFuentes,
    private val openSubtitles: ClienteSubtitulos,
    private val introDb: ClienteIntroDb,
    saltosAnime: SaltosAnime,
    private val seguimiento: Seguimiento,
    private val buscadorSiguiente: BuscadorSiguiente,
    private val reproduccion: Reproduccion,
    @Named("video") private val http: OkHttpClient,
    private val claveServicio: ClaveServicio,
    private val almacenPreferencias: AlmacenPreferencias,
    private val listaNegra: AlmacenListaNegra,
) : ViewModel() {

    var peticion: PeticionReproduccion = PeticionReproduccion.desdeJson(
        checkNotNull(estadoGuardado.get<String>(PeticionReproduccion.EXTRA)) { "Falta la petición" },
    )
        private set

    private val _estado = MutableStateFlow(
        EstadoReproductor(peticion.titulo, peticion.subtitulo, peticion.fondo, servicio = nombreServicio(), descartable = peticion.ficheroLocal == null),
    )
    val estado: StateFlow<EstadoReproductor> = _estado.asStateFlow()

    /** El Dolby Vision que suena, con el renderizador de vídeo (antes que el reproductor, que lo usa al crearse). */
    private val dvEnCurso = DolbyVisionEnCurso()

    val reproductor: ExoPlayer = crearReproductor()

    private var hallazgo: Hallazgo? = null
    /** Lo que se buscó y con qué preferencias: el salto solo de fuente vuelve a elegir con ello. */
    private var busquedaHecha: Busqueda? = null
    private var preferenciasHechas: Preferencias? = null
    private var elegido: Candidato? = null
    /** La línea de la fuente tal como la da el motor; arriba se enseña con el audio de la pista que suena. */
    private var lineaFuente: String? = null
    private var urlAddon: String? = peticion.urlAddon
    /** IntroDB y, en series de anime, AniSkip con la duración real (regla común de saltos). */
    private val saltosVideo = SaltosDelVideo(saltosAnime)
    private val saltos: Saltos get() = saltosVideo.actuales
    private var saltosRegistrados: Saltos? = null
    private var externos: List<SubtituloExterno> = emptyList()
    private var pistasPuestas = false

    /** La fuente que suena la eligió la app (no a mano): si resulta no traer castellano, se salta a otra. */
    private var eleccionAutomatica = false

    /** Lo lee el hilo del reproductor en cada fotograma de subtítulos ([RenderizadoresConDesfase]). */
    @Volatile private var desfaseMs = 0L
    private var descartadoSiguiente = false
    private val visibilidadSalto = VisibilidadSalto()
    private val cuenta = CuentaSiguiente()
    @Volatile private var controlesVisibles = true
    private var renovadoEn = 0L

    /**
     * El vídeo puesto, con sus subtítulos de fuera. `currentMediaItem` no vale para renovar el enlace: con
     * [FuentesConDesfase] el reproductor solo ve el vídeo sin los subtítulos de fuera, y se perderían.
     */
    private var itemPuesto: MediaItem? = null
    private var empezado = false
    /** Si de lo abierto se ha visto algo: sin eso, ni «empezar», ni pausa, ni punto al salir llegan a la cuenta. */
    private var visto = VistoDeVerdad()
    private var carga: Job? = null

    /** La búsqueda de la lista de «Cambiar enlace» que va aparte (con el enlace elegido en la ficha). */
    private var listaAparte: Job? = null

    /** Lo leído de las pistas antes de saber qué fuente de la lista es la que suena (se apunta al llegar la lista). */
    private var comprobadoSinElegido: Comprobado? = null

    /** Lo que se hace aparte con la petición que suena (buscar el siguiente, renovar el enlace): muere con ella. */
    private var aparte: Job? = null
    /** El decodificador no pudo con lo elegido: se vuelve a buscar sin 4K ni Dolby Vision (una vez). */
    private var prudente = false
    /**
     * El salto solo de esta búsqueda: enlaces que ya fallaron (no se vuelve a ellos), servicios caídos y cuántos saltos
     * van. Nuevo con cada búsqueda.
     */
    private var intentos = IntentosFuente(emptyList())

    // ── Carga ───────────────────────────────────────────────────────────────────────────────────────────────────

    /**
     * La lista de «Cambiar enlace» cuando se llega con el enlace elegido en la ficha: se busca aparte, sin frenar
     * el vídeo, para poder elegir otra si esta falla. Si no llega, [EstadoReproductor.listaFallida] y [reintentarLista].
     */
    private fun buscarListaAparte(p: PeticionReproduccion, elegida: String?): Job = viewModelScope.launch {
        val busqueda = datosFuentes.busqueda(p)
        val pref = preferenciasFuentes()
        val encontrado = runCatching { motor.buscar(busqueda, pref, p.bingeGroup) }.getOrNull()
        // Cancelada (otra fuente u otro episodio), la búsqueda nueva lleva ya su propia marca.
        ensureActive()
        _estado.update { it.copy(buscandoFuentes = false) }
        if (urlAddon != elegida || hallazgo != null) return@launch
        // Sin lista (sin red, fuentes caídas): el botón sigue y la hoja deja reintentar.
        _estado.update { it.copy(listaFallida = encontrado == null) }
        val h = encontrado ?: return@launch
        hallazgo = h
        intentos = IntentosFuente(claveServicio.actuales().orden)
        busquedaHecha = busqueda
        preferenciasHechas = pref
        // En mostrables, no en lista: la elegida puede ser de lo que está en duda o de la versión original.
        val esta = h.eleccion.mostrables.firstOrNull { it.candidato.enlace?.url == elegida }
        if (esta != null && elegido == null) {
            elegido = esta.candidato
            lineaFuente = esta.linea
            // Las pistas ya se leyeron mientras llegaba la lista: lo comprobado se apunta ahora.
            comprobadoSinElegido?.let { ComprobacionesIdioma.guardar(esta.candidato, it) }
        }
        val leido = comprobadoSinElegido?.takeIf { esta != null }
        comprobadoSinElegido = null
        // Elegida a mano: si sus pistas ya dijeron latino o sin español, su fila lo dice y deja de ser la recomendada.
        val mostrables = LineasFuente.sinRepetir(h.eleccion.mostrables, elegida)
            .let { l -> if (leido != null && esta != null) ComprobacionesIdioma.corregirLista(l, esta.candidato, leido, automatica = false) else l }
        val cambiada = mostrables.firstOrNull { it.candidato == esta?.candidato }?.idioma.let { it != null && it != esta?.idioma }
        _estado.update {
            it.copy(
                fuentes = mostrables, fuente = it.fuente ?: esta?.linea, urlFuente = elegida,
                recomendada = (h.eleccion as? Eleccion.Elegido)?.mejor?.candidato?.enlace?.url?.takeIf { u -> !(cambiada && u == elegida) },
                grupoAnterior = p.grupoDelAnterior,
                variosServicios = claveServicio.actuales().orden.size > 1, anime = p.anime,
            )
        }
    }

    /** «Reintentar» en la hoja de «Cambiar enlace» cuando la lista no llegó. */
    fun reintentarLista() {
        if (hallazgo != null || listaAparte?.isActive == true) return
        _estado.update { it.copy(buscandoFuentes = true, listaFallida = false) }
        listaAparte = buscarListaAparte(peticion, urlAddon)
    }

    private fun empezar(fuente: Puntuado? = null) {
        // El enlace elegido a mano en la ficha (el de la petición) cuenta como elegido a mano: no salta solo.
        val automatica = (fuente == null && (urlAddon == null || urlAddon != peticion.urlAddon)) || saltando
        saltando = false
        eleccionAutomatica = automatica
        // Una renovación del enlace de la fuente de antes no pisa la nueva.
        aparte?.cancel()
        aparte = null
        carga?.cancel()
        listaAparte?.cancel()
        listaAparte = null
        comprobadoSinElegido = null
        pistasPuestas = false
        // Otro vídeo: lo leído de sus pistas y lo puesto solo vuelven a cero.
        vivo.olvidar()
        claveDeFormato = emptyMap()
        clavesPorLeer = emptySet()
        leidasDentro.clear()
        subPuestoSolo = null
        pistaQueSeLee = null
        releer = false
        empezado = false
        descartadoSiguiente = false
        cuenta.reiniciar()
        saltosVideo.parar()
        // Otra fuente u otro episodio es otro vídeo: los subtítulos a mano vuelven a cero.
        desfaseMs = 0
        vigilanteArranque?.cancel()
        reproductor.stop()
        _estado.update {
            it.copy(
                titulo = peticion.titulo, subtitulo = peticion.subtitulo, fondo = peticion.fondo,
                fase = if (fuente == null && urlAddon == null && peticion.ficheroLocal == null) Fase.Buscando else Fase.Preparando,
                oferta = Oferta.Ninguna, posicionMs = 0, duracionMs = 0, audios = emptyList(), subtitulos = emptyList(),
                desfaseSubtitulosMs = 0, audioFuente = null, buscandoFuentes = false, listaFallida = false, avisoIdioma = null,
            )
        }
        carga = viewModelScope.launch {
            // De una serie sin «siguiente» dicho por quien la abrió, se busca aquí para la cuenta atrás.
            // Lo descargado se ve suelto: sin red no se sabría buscar el siguiente.
            peticion.episodio?.takeIf { peticion.siguiente == null && peticion.ficheroLocal == null }?.let { e ->
                runCatching { buscadorSiguiente.despues(peticion, e) }.getOrNull()?.let { peticion = peticion.copy(siguiente = it) }
            }
            val p = peticion
            // Lo de fuera se pide en cuanto se sabe qué fichero va a sonar (con su nombre se ve qué casa con la copia),
            // mientras el servicio lo prepara; lo de una descarga, de su `castellano.srt`.
            // Lo que va llegando, por si la espera de abajo se acaba antes de leerlos todos.
            val parcial = java.util.concurrent.atomic.AtomicReference<List<SubtituloExterno>>(emptyList())
            fun pedirFuera(fichero: String?, tamano: Long?) = async {
                SubtitulosDeFuera.preparar(
                    openSubtitles, p.imdb, p.episodio?.temporada, p.episodio?.episodio,
                    fichero, tamano, carpetaSubtitulos(contexto), avance = { parcial.set(it) },
                )
            }
            var subs = p.subtituloLocal?.let { ruta -> async { listOfNotNull(SubtitulosDeFuera.local(ruta)) } }
                // Una descarga sin `castellano.srt`: si hay red, se pregunta fuera como siempre.
                ?: if (p.ficheroLocal != null) pedirFuera(null, null) else null
            val pasos = async { introDb.saltos(p.imdb, p.episodio?.temporada, p.episodio?.episodio) }
            // En anime, el episodio de MyAnimeList se busca ya; AniSkip, en cuanto se sepa la duración.
            if (p.ficheroLocal == null) saltosVideo.empezar(viewModelScope, p.anime, p.imdb, p.episodio?.temporada, p.episodio?.episodio)
            val guardado = async { if (p.posicionMs != null) null else runCatching { seguimiento.progresoGuardado(p) }.getOrNull() }

            val url: String = p.ficheroLocal?.let { Uri.fromFile(File(it)).toString() } ?: run {
                if (fuente != null) {
                    elegido = fuente.candidato
                    urlAddon = fuente.candidato.enlace?.url
                    lineaFuente = fuente.linea
                    _estado.update { it.copy(fuente = fuente.linea, urlFuente = urlAddon) }
                } else if (urlAddon != null && hallazgo == null) {
                    // Llega con el enlace elegido en la ficha: la lista de «Cambiar enlace» se busca aparte, sin
                    // frenar el vídeo, para poder elegir otra si esta falla.
                    _estado.update { it.copy(buscandoFuentes = true, listaFallida = false) }
                    listaAparte = buscarListaAparte(p, urlAddon)
                } else if (urlAddon == null) {
                    val busqueda = datosFuentes.busqueda(p)
                    val pref = preferenciasFuentes()
                    val h = motor.buscar(busqueda, pref, p.bingeGroup)
                    hallazgo = h
                    intentos = IntentosFuente(claveServicio.actuales().orden)
                    busquedaHecha = busqueda
                    preferenciasHechas = pref
                    val mejor = (h.eleccion as? Eleccion.Elegido)?.mejor?.candidato?.enlace?.url
                    _estado.update {
                        it.copy(
                            fuentes = LineasFuente.sinRepetir(h.eleccion.mostrables, mejor), recomendada = mejor, grupoAnterior = p.grupoDelAnterior,
                            variosServicios = claveServicio.actuales().orden.size > 1, anime = p.anime,
                        )
                    }
                    when (val e = h.eleccion) {
                        is Eleccion.Elegido -> {
                            elegido = e.mejor.candidato
                            urlAddon = e.mejor.candidato.enlace?.url
                            lineaFuente = e.mejor.linea
                            _estado.update { it.copy(fuente = e.mejor.linea, urlFuente = urlAddon) }
                        }
                        is Eleccion.SinEleccion -> {
                            val causa = when {
                                e.lista.isEmpty() && h.fallos.isNotEmpty() ->
                                    TextoSinEleccion.Causa(FallosFuentes.texto(h.fallos), irAFuentes = false)
                                else -> TextoSinEleccion.causa(p.titulo, e.motivo, nombreServicio())
                            }
                            _estado.update { it.copy(vose = e.vose) }
                            fallar(causa.texto, cambiar = e.mostrables.isNotEmpty(), irAFuentes = causa.irAFuentes)
                            return@launch
                        }
                    }
                }
                val c = elegido
                subs = pedirFuera(c?.enlace?.filename, c?.enlace?.videoSize ?: c?.bytes)
                when (val r = motor.resolverUrl(urlAddon!!, elegido?.servicio)) {
                    is Resolucion.Lista -> r.url
                    Resolucion.NoEnCache -> {
                        if (automatica && saltarDeFuente(r)) return@launch
                        val causa = "Este enlace aún no está en ${nombreServicio()}. Elige otro en «Cambiar enlace»."
                        // Una fuente elegida a mano dice su propio fallo, no el del correo de antes.
                        fallar(if (automatica) intentos.textoFinal(causa, r) else causa, cambiar = true)
                        return@launch
                    }
                    is Resolucion.Fallo -> {
                        // Sin red no se salta; un fallo de la cuenta salta al siguiente servicio (IntentosFuente); el
                        // bloqueo por correo de AllDebrid y el vídeo de error, al enlace siguiente.
                        if (automatica && saltarDeFuente(r)) return@launch
                        // Elegida a mano, «Cambiar enlace» sale aunque la lista aún esté llegando.
                        fallar(if (automatica) intentos.textoFinal(r.causa, r) else r.causa, cambiar = !automatica || _estado.value.fuentes.size > 1)
                        return@launch
                    }
                }
            }

            // Sin red (lo descargado) nada de esto debe hacer esperar.
            saltosVideo.introDb(withTimeoutOrNull(2_500) { pasos.await() } ?: Saltos())
            // Bajar y leer unos pocos descargados tarda un poco más que preguntar: hasta 4 s desde aquí.
            // Si no da tiempo a todos, lo leído hasta entonces; lo demás se deja de pedir.
            externos = withTimeoutOrNull(4_000) { subs?.await() } ?: parcial.get().also { subs?.cancel() }
            reproducir(url, p.posicionMs, withTimeoutOrNull(3_000) { guardado.await() })
        }
    }

    /** Empieza en [inicioMs] o, si no se sabe, en el [progreso] guardado (en %), que se convierte al saber la duración. */
    private fun reproducir(url: String, inicioMs: Long?, progreso: Double?) {
        val p = peticion
        // Los descargados que salen en la lista: todos van ya en el vídeo, para poder probar otro sin salir.
        val deFuera = ListaSubtitulos.descargados(SubtitulosCastellano.opciones(emptyList(), externos))
        val item = MediaItem.Builder()
            .setUri(url)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(p.titulo)
                    .setSubtitle(p.subtitulo)
                    .setArtworkUri(p.fondo?.let(Uri::parse))
                    .build(),
            )
            .setSubtitleConfigurations(
                deFuera.map {
                    MediaItem.SubtitleConfiguration.Builder(it.fichero?.let { f -> Uri.fromFile(File(f)) } ?: Uri.parse(it.url))
                        .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                        .setLanguage("es")
                        .setLabel("Descargado")
                        .setId(EXTERNO + it.id)
                        .build()
                },
            )
            .build()
        itemPuesto = item
        // Un vídeo nuevo empieza otra vez por el decodificador de Dolby Vision (salvo lo recordado del aparato).
        dvEnCurso.forzarCapaBase = false
        if (inicioMs != null && inicioMs > 0) reproductor.setMediaItem(item, inicioMs) else reproductor.setMediaItem(item)
        progresoPendiente = progreso
        reproductor.prepare()
        reproductor.playWhenReady = true
        _estado.update { it.copy(fase = Fase.Preparando) }
        vigilarArranque()
    }

    /** Lo vigila [vigilarArranque]: nuevo con cada vídeo puesto. */
    private var vigilanteArranque: Job? = null
    @Volatile private var primeraImagen = false

    /**
     * Que la fuente puesta saque la primera imagen ([ArranqueVigilado]): un Dolby Vision 7 u 8 sin imagen se reintenta
     * por la capa base y una fuente con datos que no arranca cuenta como fallo, en vez del círculo de carga eterno.
     */
    private fun vigilarArranque() {
        vigilanteArranque?.cancel()
        primeraImagen = false
        val item = itemPuesto ?: return
        vigilanteArranque = viewModelScope.launch {
            val inicio = SystemClock.elapsedRealtime()
            var conDatosDesde = 0L
            while (isActive) {
                delay(ArranqueVigilado.SONDEO_MS)
                if (itemPuesto !== item) return@launch
                val ahora = SystemClock.elapsedRealtime()
                val posicion = reproductor.currentPosition.coerceAtLeast(0L)
                val cargado = (reproductor.bufferedPosition - posicion).coerceAtLeast(0L)
                if (conDatosDesde == 0L && cargado >= ArranqueVigilado.DV_CARGADO_MS) conDatosDesde = ahora
                val pistas = reproductor.currentTracks
                val formato = reproductor.videoFormat
                val perfil = perfilDolbyVision(formato)
                val veredicto = ArranqueVigilado.evaluar(
                    transcurridoMs = ahora - inicio,
                    primeraImagen = primeraImagen,
                    sinVideo = !pistas.isEmpty && !pistas.containsType(C.TRACK_TYPE_VIDEO),
                    hayError = reproductor.playerError != null || _estado.value.fase is Fase.Fallo,
                    cargadoMs = cargado,
                    msConDatos = if (conDatosDesde == 0L) -1L else ahora - conDatosDesde,
                    capaBasePosible = PerfilDolbyVision.conCapaBase(perfil) && !dvEnCurso.capaBase && !dvEnCurso.forzarCapaBase,
                )
                when (veredicto) {
                    ArranqueVigilado.Veredicto.ESPERAR -> continue
                    ArranqueVigilado.Veredicto.DEJAR -> return@launch
                    else -> {
                        Log.w(
                            TAG_ARRANQUE,
                            "Sin imagen a los ${(ahora - inicio) / 1000} s con ${cargado / 1000} s cargados " +
                                "(${formato?.codecs ?: formato?.sampleMimeType} ${formato?.width}x${formato?.height}, " +
                                "capa base=${dvEnCurso.capaBase || dvEnCurso.forzarCapaBase}): $veredicto",
                        )
                        if (veredicto == ArranqueVigilado.Veredicto.CAPA_BASE) {
                            val pos = puntoActual()
                            guardarPunto()
                            dolbyVisionSinImagen(formato, perfil, "sin imagen", pos)
                        } else {
                            arranqueFallido(formato, perfil)
                        }
                        return@launch
                    }
                }
            }
        }
    }

    /** El perfil de Dolby Vision del vídeo que suena; null si no es Dolby Vision. */
    private fun perfilDolbyVision(f: androidx.media3.common.Format?): Int? =
        if (f?.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION || f?.codecs?.startsWith("dv") == true) PerfilDolbyVision.de(f.codecs) ?: 0 else null

    /**
     * Un Dolby Vision que no sale ([motivo]: el error del decodificador o la imagen que no llega): con capa base y sin
     * haberla probado, la misma fuente en el mismo punto por ella; si no, no tiene remedio en este aparato y se salta a
     * otra fuente de la lista. Lo que pasa se recuerda por perfil ([CapacidadesAparato]). true si ya está atendido.
     * [pos]: donde iba, leído antes de dar la reproducción por parada.
     */
    private fun dolbyVisionSinImagen(f: androidx.media3.common.Format?, perfil: Int?, motivo: String, pos: Long?): Boolean {
        val conocido = perfil?.takeIf { it > 0 }
        // Ya reintentada (o ya por HEVC): no se reintenta otra vez.
        val yaPorCapaBase = dvEnCurso.capaBase || dvEnCurso.forzarCapaBase
        val (accion, fallos) = CapacidadesAparato.fallosDolbyVision().tras(conocido, yaPorCapaBase)
        // Se recuerda por perfil: el 7 que falló va directo por la capa base la próxima vez.
        CapacidadesAparato.apuntar(fallos)
        Log.i(RenderizadorVideoDv.TAG, "Falló Dolby Vision ${f?.codecs} perfil $conocido ($motivo): $accion")
        if (accion == TrasFalloDolbyVision.CAPA_BASE && itemPuesto != null) {
            // La misma fuente, en el mismo punto, por la capa base (HDR10 o SDR) con el decodificador HEVC.
            dvEnCurso.forzarCapaBase = true
            reproductor.setMediaItem(itemPuesto!!, pos ?: 0L)
            reproductor.prepare()
            reproductor.playWhenReady = true
            _estado.update { it.copy(fase = Fase.Preparando) }
            vigilarArranque()
            return true
        }
        // Sin remedio: no se vuelve a recomendar Dolby Vision en este aparato y se salta ya a otra fuente de la lista
        // sin él, sin buscar otra vez. Lo que queda en «Cambiar enlace» lo avisa.
        if (fallos.noVa) {
            preferenciasHechas = preferenciasHechas?.copy(dolbyVision = false)
            _estado.update { e -> e.copy(fuentes = e.fuentes.map(::marcarSinDolbyVision)) }
        }
        return peticion.ficheroLocal == null &&
            saltarDeFuente(Resolucion.Fallo("Este dispositivo no reproduce el Dolby Vision de este enlace"))
    }

    /**
     * La fuente ha cargado vídeo y no saca imagen ([ArranqueVigilado]): se para y cuenta como una fuente que falla. Un
     * Dolby Vision pasa por [dolbyVisionSinImagen] (ya sin reintento); lo demás salta a la siguiente con los topes de
     * siempre. Si no se puede saltar, se dice que falla para elegir otra.
     */
    private fun arranqueFallido(f: androidx.media3.common.Format?, perfil: Int?) {
        val pos = puntoActual()
        guardarPunto()
        reproductor.stop()
        if (perfil != null) {
            dvEnCurso.forzarCapaBase = true
            if (dolbyVisionSinImagen(f, perfil, "no arranca", pos)) return
        } else if (peticion.ficheroLocal == null && saltarDeFuente(Resolucion.Fallo("Este enlace no arranca"))) {
            return
        }
        val otras = _estado.value.fuentes.size > 1
        fallar(
            if (otras) "Este enlace no arranca. Elige otro en «Cambiar enlace»." else "Este enlace no arranca y no hay otro para este título.",
            cambiar = otras,
        )
    }

    private var progresoPendiente: Double? = null

    /** El cambio de fuente en curso lo ha hecho la app sola: si también falla, se sigue saltando. */
    private var saltando = false

    /**
     * La fuente que se eligió sola no va ([r]: el servicio no la prepara, el archivo no se lee, la cuenta falla): se
     * vuelve a elegir sin las que fallaron, primero en el mismo servicio y luego en el siguiente, y se salta solo si el
     * selector elige una (con el tope de [IntentosFuente]). Lo sin confirmar, dudoso o no cacheado se queda en la
     * lista, sin reproducir. La que se elige a mano no salta: se le dice qué pasa.
     */
    private fun saltarDeFuente(r: Resolucion): Boolean {
        val h = hallazgo ?: return false
        val c = elegido ?: return false
        val otra = intentos.tras(c, r, h.eleccion.lista, busquedaHecha?.peticion ?: return false, preferenciasHechas ?: return false)
            ?: return false
        cambiarFuente(otra, sola = true)
        return true
    }

    /**
     * Lo que traen las pistas de verdad se apunta por la huella del enlace (regla común, sección 4). Si la fuente que
     * eligió la app no trae audio en castellano (o solo latino), se salta a la siguiente segura sin preguntar, igual que
     * cuando un enlace falla. true si ha saltado. Si no queda otra segura, sigue sonando y se avisa. Con el
     * enlace elegido en la ficha y la lista aún sin llegar, lo leído se apunta cuando llegue ([buscarListaAparte]).
     */
    private fun comprobarIdioma(audios: List<Pista>): Boolean {
        if (peticion.anime) return false
        val comprobado = ComprobacionesIdioma.de(audios) ?: return false
        val c = elegido ?: run { comprobadoSinElegido = comprobado; return false }
        ComprobacionesIdioma.guardar(c, comprobado)
        if (comprobado != Comprobado.LATINO && comprobado != Comprobado.SIN_ESPANOL) return false
        // Elegida por la app, sale de la lista; elegida a mano, se queda con su idioma de verdad. En las dos, deja de
        // ser la recomendada, y lo apuntado hace que no se vuelva a recomendar ni a decir «Castellano».
        val url = c.enlace?.url
        _estado.update { e ->
            e.copy(
                fuentes = ComprobacionesIdioma.corregirLista(e.fuentes, c, comprobado, eleccionAutomatica),
                recomendada = e.recomendada.takeIf { it != url },
            )
        }
        Log.i(ETIQUETA_IDIOMA, "La fuente que suena es ${comprobado.name.lowercase()} por sus pistas" + if (eleccionAutomatica) ": se salta" else ": elegida a mano, sigue")
        if (!eleccionAutomatica) return false
        if (saltarDeFuente(Resolucion.Fallo("Este enlace no trae audio en castellano."))) return true
        _estado.update { it.copy(avisoIdioma = AvisoIdioma.texto(comprobado)) }
        return false
    }

    /** «Seguir así» en el aviso de [EstadoReproductor.avisoIdioma]. */
    fun descartarAvisoIdioma() {
        _estado.update { it.copy(avisoIdioma = null) }
    }

    /**
     * «No es este título» o «No está en castellano» en «Cambiar enlace»: el enlace que suena se aparta (no vuelve a
     * salir ni a elegirse hasta restablecerlo en Ajustes) y se salta al siguiente que la app elegiría sola. true si ha
     * saltado; si no hay a cuál, sigue sonando y se dice que se elija otro.
     */
    fun descartarEnlace(motivo: MotivoDescarte): Boolean {
        if (peticion.ficheroLocal != null) return false
        // Por la huella de lo que suena; con el enlace elegido en la ficha y la lista aún sin llegar, por su dirección.
        val huella = elegido?.let(HuellaEnlace::de) ?: urlAddon ?: return false
        val temporada = peticion.episodio?.temporada
        val episodio = peticion.episodio?.episodio
        listaNegra.apartar(huella, temporada, episodio)
        val url = urlAddon
        _estado.update { e ->
            e.copy(
                fuentes = e.fuentes.filterNot { ListaNegraFuentes.contiene(it.candidato, temporada, episodio) },
                recomendada = e.recomendada.takeIf { it != url },
            )
        }
        // Es una tanda nueva: los topes del salto vuelven a empezar, pero lo que ya falló se sigue recordando.
        if (intentos.sinOrden) intentos = IntentosFuente(claveServicio.actuales().orden) else intentos.nuevaTanda()
        val saltado = saltarDeFuente(Resolucion.Fallo(motivo.aviso))
        avisarUnRato(if (saltado) motivo.aviso else motivo.avisoSinSalto)
        return saltado
    }

    private var quitarAviso: Job? = null

    private fun avisarUnRato(texto: String) {
        _estado.update { it.copy(aviso = texto) }
        quitarAviso?.cancel()
        quitarAviso = viewModelScope.launch {
            delay(AVISO_MS)
            _estado.update { if (it.aviso == texto) it.copy(aviso = null) else it }
        }
    }

    private fun fallar(causa: String, cambiar: Boolean, irAFuentes: Boolean = false) {
        // Con el fallo a la vista no sigue sonando nada detrás.
        vigilanteArranque?.cancel()
        reproductor.stop()
        _estado.update { it.copy(fase = Fase.Fallo(causa, cambiar, irAFuentes), cargando = false, reproduciendo = false) }
    }

    // ── Lo que pide la pantalla ─────────────────────────────────────────────────────────────────────────────────

    fun alternar() {
        if (reproductor.isPlaying) reproductor.pause() else {
            if (reproductor.playbackState == Player.STATE_ENDED) reproductor.seekTo(0)
            reproductor.play()
        }
    }

    fun pausar() = reproductor.pause()

    fun saltar(ms: Long) {
        val destino = (reproductor.currentPosition + ms).coerceIn(0, reproductor.duration.coerceAtLeast(0))
        reproductor.seekTo(destino)
        _estado.update { it.copy(posicionMs = destino) }
    }

    fun irA(ms: Long) {
        reproductor.seekTo(ms)
        _estado.update { it.copy(posicionMs = ms) }
    }

    fun reintentar() = empezar()

    /**
     * Otra petición con el reproductor abierto (la pantalla es `singleTask`): lo que sonaba guarda su punto y su «stop»
     * de Trakt, como al salir, y se pasa a la nueva desde cero. Lo mismo otra vez no corta nada.
     */
    fun nuevaPeticion(nueva: PeticionReproduccion) {
        if (!peticion.esDistintaDe(nueva)) return
        guardarPunto(final = true)
        visto = VistoDeVerdad()
        // Lo que iba con la anterior no se aplica a la nueva.
        aparte?.cancel()
        aparte = null
        renovadoEn = 0L
        peticion = nueva
        estadoGuardado[PeticionReproduccion.EXTRA] = nueva.aJson()
        urlAddon = nueva.urlAddon
        hallazgo = null
        elegido = null
        lineaFuente = null
        prudente = false
        saltando = false
        intentos = IntentosFuente(emptyList())
        saltosVideo.parar()
        externos = emptyList()
        progresoPendiente = null
        // Otro título u otro episodio: los paneles abiertos se cierran (cuenta como un cambio de episodio).
        _estado.value = EstadoReproductor(
            nueva.titulo, nueva.subtitulo, nueva.fondo, servicio = nombreServicio(), cambiosEpisodio = _estado.value.cambiosEpisodio + 1,
            descartable = nueva.ficheroLocal == null,
        )
        empezar()
    }

    fun cambiarFuente(f: Puntuado) = cambiarFuente(f, sola = false)

    private fun cambiarFuente(f: Puntuado, sola: Boolean) {
        saltando = sola
        // El punto se lee antes de guardarlo: guardarPunto() da la reproducción por parada.
        val pos = puntoActual()
        guardarPunto()
        peticion = peticion.copy(posicionMs = pos, textoFuente = f.candidato.texto, bingeGroup = f.candidato.bingeGroup)
        empezar(f)
    }

    fun ofertaPulsada() {
        when (val o = _estado.value.oferta) {
            is Oferta.Saltar -> irA(o.hastaMs)
            is Oferta.Siguiente -> siguiente()
            Oferta.Ninguna -> Unit
        }
    }

    fun descartarSiguiente() {
        descartadoSiguiente = true
        _estado.update { it.copy(oferta = Oferta.Ninguna, ofertaVisible = false) }
    }

    /** La pantalla avisa de si los controles están a la vista: con ellos vuelve el botón de saltar. */
    fun controlesVisibles(visibles: Boolean) {
        controlesVisibles = visibles
        val o = _estado.value.oferta
        _estado.update { it.copy(ofertaVisible = visibilidadSalto.visible(o, visibles, SystemClock.elapsedRealtime())) }
    }

    fun siguiente() {
        val s = peticion.siguiente ?: return
        guardarPunto(final = true)
        visto = VistoDeVerdad()
        // Ya, antes de buscar: lo que enseñaba una hoja abierta era del episodio que se deja.
        _estado.update { it.copy(cambiosEpisodio = it.cambiosEpisodio + 1) }
        aparte?.cancel()
        aparte = viewModelScope.launch {
            val despues = runCatching { buscadorSiguiente.despues(peticion, s) }.getOrNull()
            val grupo = elegido?.bingeGroup ?: peticion.bingeGroup
            peticion = peticion.paraEpisodio(s, despues, grupo)
            urlAddon = null
            hallazgo = null
            elegido = null
            lineaFuente = null
            _estado.update { it.copy(fuente = null, urlFuente = null, fuentes = emptyList()) }
            aparte = null // este mismo trabajo: que empezar() no se cancele a sí mismo
            empezar()
        }
    }

    fun elegirAudio(clave: String) {
        val (g, i) = clave.split(":").map(String::toInt)
        val grupo = reproductor.currentTracks.groups.getOrNull(g) ?: return
        reproductor.trackSelectionParameters = reproductor.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(grupo.mediaTrackGroup, i))
            .build()
    }

    fun elegirSubtitulos(clave: String) {
        // Elegida a mano: deja de ser «la que puso la app».
        subPuestoSolo = null
        val b = reproductor.trackSelectionParameters.buildUpon()
        if (clave == NINGUNO) {
            b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            val (g, i) = clave.split(":").map(String::toInt)
            val grupo = reproductor.currentTracks.groups.getOrNull(g) ?: return
            b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setOverrideForType(TrackSelectionOverride(grupo.mediaTrackGroup, i))
        }
        reproductor.trackSelectionParameters = b.build()
    }

    fun adelantarSubtitulos() = desfase(DesfaseSubtitulos.adelantar(desfaseMs))

    fun retrasarSubtitulos() = desfase(DesfaseSubtitulos.retrasar(desfaseMs))

    fun restablecerSubtitulos() = desfase(0)

    /** Otro modo de imagen (la hoja o el pellizco): se ve al momento y se guarda para lo siguiente. */
    fun elegirImagen(ajuste: AjusteImagen) {
        if (_estado.value.ajusteImagen == ajuste) return
        _estado.update { it.copy(ajusteImagen = ajuste) }
        viewModelScope.launch { runCatching { almacenPreferencias.ajusteImagen(ajuste) } }
    }

    private fun desfase(ms: Long) {
        desfaseMs = ms
        _estado.update { it.copy(desfaseSubtitulosMs = ms) }
    }

    /** Al salir con Atrás: guarda el punto (o lo marca visto) antes de soltar el reproductor. */
    fun salir() {
        guardarPunto(final = true)
        reproductor.pause()
    }

    /** Dónde seguir con otra fuente: lo que se lleva visto o, sin haber empezado, dónde se pidió empezar. */
    private fun puntoActual(): Long? =
        if (empezado) reproductor.currentPosition.takeIf { it > 0 } ?: peticion.posicionMs else peticion.posicionMs

    @OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
    private fun guardarPunto(final: Boolean = false) {
        if (!empezado) return
        val p = peticion
        val progreso = Avance.progreso(reproductor.currentPosition, reproductor.duration)
        empezado = false
        // Abrir y salir sin ver nada no toca el punto: subirlo otra vez lo dejaría como recién visto.
        visto.mirar(reproductor.currentPosition)
        if (!visto.cuenta) return
        // Fuera del ciclo del ViewModel: salir no debe cortar la subida.
        kotlinx.coroutines.GlobalScope.launch {
            runCatching { if (final) seguimiento.parar(p, progreso) else seguimiento.pausar(p, progreso) }
        }
    }

    // ── Reproductor ─────────────────────────────────────────────────────────────────────────────────────────────

    private fun crearReproductor(): ExoPlayer {
        // ffmpeg solo para lo que el móvil no decodifica (DTS, TrueHD…): primero los decodificadores del aparato. La
        // imagen MPEG-4 Parte 2 (DivX, Xvid) la decodifica siempre la app (RenderizadorMpeg4).
        val renderizadores = RenderizadoresConDesfase(contexto, dvEnCurso) { desfaseMs }
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)
        val red = OkHttpDataSource.Factory(http).setUserAgent(ModuloReproductor.AGENTE)
        val datos = DefaultDataSource.Factory(contexto, red)
        return ExoPlayer.Builder(contexto, renderizadores)
            // Los subtítulos de fuera saltan con el desfase de los subtítulos a mano: al saltar no se pierden.
            // En los AVI, el sonido con los tiempos de FFmpeg (ExtractoresAvi): el de Media3 iba casi medio segundo
            // adelantado en los DivX.
            // Y el texto de las pistas de subtítulos del vídeo según se extrae, aunque no se vean.
            .setMediaSourceFactory(
                FuentesConDesfase(DefaultMediaSourceFactory(datos, ExtractoresConLectura(ExtractoresAvi(), ::alLeerDentro)), datos) { desfaseMs },
            )
            .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(20_000, 90_000, 2_000, 4_000).build())
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(SALTO)
            .setSeekForwardIncrementMs(SALTO)
            .build()
            .apply {
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setPreferredAudioLanguages("es", "spa")
                    .setPreferredTextLanguages("es", "spa")
                    .build()
            }
    }

    private val oyente = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _estado.update { it.copy(reproduciendo = isPlaying) }
            if (empezado) visto.mirar(reproductor.currentPosition)
            if (!visto.cuenta) return
            if (!isPlaying && empezado && reproductor.playbackState == Player.STATE_READY) {
                val p = peticion
                val progreso = Avance.progreso(reproductor.currentPosition, reproductor.duration)
                viewModelScope.launch { runCatching { seguimiento.pausar(p, progreso) } }
            } else if (isPlaying && empezado) {
                val p = peticion
                val progreso = Avance.progreso(reproductor.currentPosition, reproductor.duration)
                viewModelScope.launch { runCatching { seguimiento.empezar(p, progreso) } }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _estado.update { it.copy(cargando = playbackState == Player.STATE_BUFFERING) }
            if (playbackState == Player.STATE_READY) {
                progresoPendiente?.let { pct ->
                    progresoPendiente = null
                    val ms = Avance.retomarEn(pct, reproductor.duration)
                    if (ms > 0) reproductor.seekTo(ms)
                }
                saltosVideo.duracion(viewModelScope, reproductor.duration)
                if (!empezado) {
                    // El «empezar» de Trakt lo manda onIsPlayingChanged, que llega justo después, si ya se había
                    // visto algo (otro enlace del mismo título); si no, vigilar() cuando se vea.
                    empezado = true
                    visto.arrancar(reproductor.currentPosition, sigue = true)
                    _estado.update { it.copy(fase = Fase.Reproduciendo) }
                }
            }
            if (playbackState == Player.STATE_ENDED) {
                if (peticion.siguiente != null && !descartadoSiguiente) siguiente() else guardarPunto(final = true)
            }
        }

        override fun onRenderedFirstFrame() {
            primeraImagen = true
        }

        override fun onTracksChanged(tracks: Tracks) {
            ponerPistas(tracks)
        }

        override fun onCues(cueGroup: CueGroup) {
            leerEnVivo(cueGroup)
        }

        override fun onPlayerError(error: PlaybackException) {
            val http = generateSequence(error.cause) { it.cause }.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
            val caducado = http?.responseCode in setOf(403, 404, 410)
            val ahora = System.currentTimeMillis()
            if (caducado && urlAddon != null && ahora - renovadoEn > 30_000) {
                // Los enlaces del servicio caducan: se pide otro al addon y se sigue donde iba.
                renovadoEn = ahora
                val pos = reproductor.currentPosition
                val url = urlAddon!!
                aparte?.cancel()
                aparte = viewModelScope.launch {
                    when (val r = motor.resolverUrl(url, elegido?.servicio)) {
                        is Resolucion.Lista -> {
                            val item = itemPuesto?.buildUpon()?.setUri(r.url)?.build() ?: return@launch
                            itemPuesto = item
                            val sinImagen = !primeraImagen
                            reproductor.setMediaItem(item, pos)
                            reproductor.prepare()
                            reproductor.play()
                            if (sinImagen) vigilarArranque()
                        }
                        else -> fallar(causa(error), cambiar = _estado.value.fuentes.size > 1)
                    }
                }
                return
            }
            // Antes de guardar el punto, que da la reproducción por parada.
            val habiaEmpezado = empezado
            val pos = puntoActual()
            guardarPunto()
            if (error.errorCode in DECODIFICADOR) {
                // 4K o Dolby Vision: se busca otra vez sin ellos. Lo que ya cabría en esa búsqueda la repetiría: se
                // salta a la fuente siguiente sin la que falló y, si no hay, se dice claro.
                val f = (error as? ExoPlaybackException)?.rendererFormat
                val dv = f?.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION || f?.codecs?.startsWith("dv") == true
                val alto = f?.height?.takeIf { it > 0 }
                if (dv && dolbyVisionSinImagen(f, perfilDolbyVision(f), error.errorCodeName, pos)) return
                when (TrasFalloImagen.accion(alto, dv, prudente, peticion.ficheroLocal != null)) {
                    TrasFalloImagen.Accion.PRUDENTE -> {
                        prudente = true
                        peticion = peticion.copy(posicionMs = pos, bingeGroup = null, grupoAnterior = null)
                        urlAddon = null
                        hallazgo = null
                        elegido = null
                        lineaFuente = null
                        _estado.update { it.copy(fuente = null, urlFuente = null, fuentes = emptyList()) }
                        empezar()
                        return
                    }
                    TrasFalloImagen.Accion.OTRA_FUENTE -> {
                        if (saltarDeFuente(Resolucion.Fallo("Este dispositivo no puede reproducir el vídeo"))) return
                        val otras = _estado.value.fuentes.size > 1
                        fallar(TrasFalloImagen.texto(hayOtras = otras), cambiar = otras)
                        return
                    }
                    // Lo descargado: el aviso de siempre, abajo.
                    TrasFalloImagen.Accion.RENDIRSE -> Unit
                }
            }
            if (error.errorCode in ILEGIBLE && !habiaEmpezado) {
                // Archivo que no se puede leer (un .rar, un vídeo roto): se prueba la siguiente fuente sin preguntar.
                if (saltarDeFuente(Resolucion.Fallo("El archivo no se puede leer"))) return
            }
            fallar(causa(error), cambiar = _estado.value.fuentes.size > 1)
        }
    }

    /** Una fuente Dolby Vision de la lista, con el aviso de que el aparato no puede con ella (ver [ListasFuentes]). */
    private fun marcarSinDolbyVision(p: Puntuado): Puntuado =
        if (p.calidad.hdr == Hdr.DV) p.copy(excesos = p.excesos + Exceso.DOLBY_VISION) else p

    /** El servicio de lo que suena (con varios, el de su fuente); si no se sabe, el primero. */
    private fun nombreServicio(): String = elegido?.servicio?.nombre ?: claveServicio.actual().servicio.nombre

    private fun causa(e: PlaybackException): String = when (e.errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Se ha cortado la conexión con ${nombreServicio()}."
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> {
            val codigo = generateSequence(e.cause) { it.cause }.filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
                .firstOrNull()?.responseCode
            "${nombreServicio()} no sirve el vídeo" + (codigo?.let { " (error $it)" } ?: "") + "."
        }
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "No se encuentra el archivo descargado."
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ->
            TrasFalloImagen.texto(hayOtras = _estado.value.fuentes.size > 1, local = peticion.ficheroLocal != null)
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED -> "El archivo de este enlace está dañado o no se puede leer."
        PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED -> "No se pudo abrir el sonido del móvil."
        else -> "No se pudo reproducir (${e.errorCodeName})."
    }

    /** Lo que se va leyendo de las pistas de texto del vídeo mientras suenan (regla común, punto 1). */
    private val vivo = LecturaEnVivo()

    /** La pista de subtítulos que puso la app sola (`grupo:indice`); null si no puso ninguna o la cambió el usuario. */
    private var subPuestoSolo: String? = null

    /** La pista del vídeo que suena ahora, si es de texto del vídeo (lo de fuera ya está leído). */
    private var pistaQueSeLee: String? = null

    /**
     * Cada línea que sale de una pista del vídeo se apunta; si con ella resulta latina o automática y la había puesto
     * la app sola, se cambia por lo que diga la regla ahora (el descargado bueno o nada). Elegida a mano se quita
     * también, porque ni lo latino ni lo automático se ofrecen y quedaría puesta sin fila en la lista.
     */
    private fun leerEnVivo(cues: CueGroup) {
        val clave = pistaQueSeLee ?: return
        // Si ya llega al extraerla ([alLeerDentro]), no se cuenta dos veces.
        if (clave in leidasDentro) return
        val lineas = cues.cues.mapNotNull { it.text?.toString() }.flatMap { it.lines() }
        if (!vivo.apuntar(clave, lineas)) return
        if (hayQueReelegir(clave)) releer = true
        ponerPistas(reproductor.currentTracks)
    }

    private var releer = false

    /** Lo que suena ha resultado latino o automático y la regla tiene que elegir otra vez (ver [leerEnVivo]). */
    private fun hayQueReelegir(clave: String): Boolean =
        subPuestoSolo == clave ||
            pistaQueSeLee == clave && vivo.lecturas[clave]?.let { it.variante == Variante.LATINO || it.automatica } == true

    /** El `id` del formato de cada pista de texto del vídeo y su clave (`grupo:indice`), de las últimas pistas. */
    private var claveDeFormato: Map<String, String> = emptyMap()

    /** Las pistas «Castellano» del vídeo que se leen al extraerlas aunque no se vean ([SubtitulosCastellano.porLeer]). */
    private var clavesPorLeer: Set<String> = emptySet()

    /** Las que ya dan texto al extraerlas: en pantalla no se vuelven a apuntar. */
    private val leidasDentro = mutableSetOf<String>()

    private val principal = Handler(Looper.getMainLooper())

    /** Un bloque de una pista de texto del vídeo según se extrae (llega del hilo de carga). */
    private fun alLeerDentro(idFormato: String, lineas: List<String>) {
        principal.post { apuntarDentro(idFormato, lineas) }
    }

    /**
     * Apunta un bloque de una pista «Castellano» del vídeo aunque no esté en pantalla; si con él resulta latina o de
     * traductor, cambia su nombre en la lista y, si la había puesto la app sola, se elige otra vez (como [leerEnVivo]).
     */
    private fun apuntarDentro(idFormato: String, lineas: List<String>) {
        // Con subtítulos de fuera, el reproductor junta fuentes y antepone «0:» (la del vídeo) al id que da el extractor.
        val clave = claveDeFormato[idFormato] ?: claveDeFormato["0:$idFormato"] ?: return
        if (clave !in clavesPorLeer && clave !in leidasDentro) return
        if (leidasDentro.add(clave)) android.util.Log.i("BalooPistas", "leyendo al extraer $clave")
        val antes = clave in vivo.lecturas
        val delata = vivo.apuntar(clave, lineas)
        // Para diagnosticar con `logcat -s BalooPistas` qué dice el texto de cada pista leída al extraerla.
        if (!antes) vivo.lecturas[clave]?.let { android.util.Log.i("BalooPistas", "leída al extraer $clave: $it") }
        if (!delata) return
        if (hayQueReelegir(clave)) releer = true
        ponerPistas(reproductor.currentTracks)
    }

    /** Si el audio con el que se empezó es castellano (decide forzados o completos). */
    private var audioCastellano = false

    /** Los subtítulos que se ponen solos, según la regla, en [b]. */
    private fun subtitulosSolos(b: TrackSelectionParameters.Builder, tracks: Tracks, textos: List<Pista>, deFuera: Map<String, Pair<Pista, Boolean>>) {
        val opciones = SubtitulosCastellano.opciones(textos, externos, vivo.lecturas)
        val sub: Pista? = when (EleccionPistas.subtitulos(audioCastellano, opciones)) {
            Subtitulos.NINGUNO -> null
            Subtitulos.FORZADOS -> opciones.forzados
            Subtitulos.CASTELLANO_INTERNO -> opciones.completoInterno
            Subtitulos.CASTELLANO_EXTERNO -> opciones.completoExterno?.let { deFuera[it.id]?.first }
        }
        subPuestoSolo = sub?.let { SubtitulosCastellano.clave(it) }
        if (sub == null) b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        else b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setOverrideForType(TrackSelectionOverride(tracks.groups[sub.grupo].mediaTrackGroup, sub.indice))
    }

    /** Las pistas del vídeo: la primera vez, audio en castellano y sus subtítulos; siempre, las opciones de las hojas. */
    private fun ponerPistas(tracks: Tracks) {
        val audios = mutableListOf<Pair<Pista, Boolean>>()
        val textos = mutableListOf<Pair<Pista, Boolean>>()
        // Los descargados, por su id (el de [SubtituloExterno]): la pista que les ha dado el reproductor.
        val deFuera = mutableMapOf<String, Pair<Pista, Boolean>>()
        tracks.groups.forEachIndexed { g, grupo ->
            for (i in 0 until grupo.length) {
                if (!grupo.isTrackSupported(i)) continue
                val f = grupo.getTrackFormat(i)
                val pista = Pista(
                    g, i, f.language, f.label, f.sampleMimeType ?: f.codecs, f.channelCount.takeIf { it > 0 },
                    forzada = f.selectionFlags and C.SELECTION_FLAG_FORCED != 0,
                    porDefecto = f.selectionFlags and C.SELECTION_FLAG_DEFAULT != 0,
                )
                when (grupo.type) {
                    C.TRACK_TYPE_AUDIO -> audios += pista to grupo.isTrackSelected(i)
                    C.TRACK_TYPE_TEXT ->
                        if (f.id?.contains(EXTERNO) == true) deFuera[f.id!!.substringAfter(EXTERNO)] = pista to grupo.isTrackSelected(i)
                        else textos += pista to grupo.isTrackSelected(i)
                }
            }
        }
        if (audios.isEmpty() && textos.isEmpty()) return
        // Para diagnosticar con `logcat -s BalooPistas` qué subtítulos trae un vídeo y cuál suena.
        tracks.groups.forEachIndexed { g, grupo ->
            if (grupo.type == C.TRACK_TYPE_TEXT) for (i in 0 until grupo.length) {
                val f = grupo.getTrackFormat(i)
                android.util.Log.i(
                    "BalooPistas",
                    "texto $g:$i ${f.sampleMimeType}/${f.codecs} idioma=${f.language} nombre=${f.label} " +
                        "marcas=${f.selectionFlags} admitida=${grupo.isTrackSupported(i)} elegida=${grupo.isTrackSelected(i)}",
                )
            }
        }

        if (releer) {
            // Lo que puso la app sola ha resultado latino o automático: se elige otra vez con lo que se sabe ahora.
            releer = false
            val b = reproductor.trackSelectionParameters.buildUpon()
            subtitulosSolos(b, tracks, textos.map { it.first }, deFuera)
            reproductor.trackSelectionParameters = b.build()
        }
        if (!pistasPuestas && audios.isNotEmpty()) {
            pistasPuestas = true
            if (comprobarIdioma(audios.map { it.first })) return
            val texto = peticion.textoFuente ?: elegido?.texto
            val inicial = EleccionPistas.alEmpezar(audios.map { it.first }, texto, peticion.anime, audioAnime = audioAnime)
            audioCastellano = inicial.castellano
            val b = reproductor.trackSelectionParameters.buildUpon()
            inicial.pista?.let { b.setOverrideForType(TrackSelectionOverride(tracks.groups[it.grupo].mediaTrackGroup, it.indice)) }
            subtitulosSolos(b, tracks, textos.map { it.first }, deFuera)
            reproductor.trackSelectionParameters = b.build()
            // Si lo elegido cambia algo, onTracksChanged vuelve y corrige las marcas; si no (una sola pista de
            // audio), no vuelve: las hojas y la línea de arriba se rellenan ya aquí.
        }

        val texto = peticion.textoFuente ?: elegido?.texto
        val japones = peticion.anime && audios.size == 1
        val etiquetas = EtiquetaPista.audios(audios.map { it.first }, texto, japones)
        val opcionesAudio = audios.mapIndexed { i, (p, sel) -> Opcion("${p.grupo}:${p.indice}", etiquetas[i], sel) }
        val opciones: OpcionesSubtitulos = SubtitulosCastellano.opciones(textos.map { it.first }, externos, vivo.lecturas)
        claveDeFormato = buildMap {
            textos.forEach { (p, _) -> tracks.groups[p.grupo].getTrackFormat(p.indice).id?.let { put(it, SubtitulosCastellano.clave(p)) } }
        }
        clavesPorLeer = SubtitulosCastellano.porLeer(textos.map { it.first }, vivo.lecturas).map(SubtitulosCastellano::clave).toSet()
        val textoActivo = !reproductor.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
        val elegida = (textos + deFuera.values).firstOrNull { it.second }?.first?.takeIf { textoActivo }
        pistaQueSeLee = elegida?.takeIf { p -> textos.any { it.first == p } }?.let { SubtitulosCastellano.clave(it) }
        val opcionesSubs = buildList {
            add(Opcion(NINGUNO, "Sin subtítulos", elegida == null))
            ListaSubtitulos.filas(opciones).forEach { fila ->
                val pista = fila.pista ?: fila.externo?.let { deFuera[it.id]?.first } ?: return@forEach
                add(Opcion(SubtitulosCastellano.clave(pista), fila.texto, elegida == pista, origen = fila.origen))
            }
        }
        val suena = audios.firstOrNull { it.second }?.first?.let { EtiquetaPista.corta(it, texto, japones) }
        _estado.update {
            it.copy(
                audios = opcionesAudio, subtitulos = opcionesSubs,
                fuente = lineaFuente?.let { l -> LineasFuente.conAudio(l, suena, peticion.anime) } ?: it.fuente,
                audioFuente = suena,
            )
        }
    }

    /** Cada medio segundo: posición, búfer y el botón que toca (saltar intro o créditos, siguiente episodio). */
    private suspend fun vigilar() {
        while (viewModelScope.isActive) {
            val dur = reproductor.duration.takeIf { it != C.TIME_UNSET } ?: 0
            val pos = reproductor.currentPosition
            // Rebobinar por delante de la cuenta cerrada la deja volver a salir al llegar otra vez.
            if (descartadoSiguiente && empezado && !Avance.descarteSigue(pos, dur, saltos)) descartadoSiguiente = false
            val s = saltos
            if (s != saltosRegistrados) {
                saltosRegistrados = s
                Log.i(ETIQUETA_SALTOS, "${saltosVideo.origen}: $s")
            }
            if (empezado && reproductor.isPlaying && visto.mirar(pos)) {
                val p = peticion
                val progreso = Avance.progreso(pos, reproductor.duration)
                viewModelScope.launch { runCatching { seguimiento.empezar(p, progreso) } }
            }
            val oferta = if (empezado) cuenta.oferta(pos, dur, saltos, peticion.siguiente != null, descartadoSiguiente) else Oferta.Ninguna
            val visible = visibilidadSalto.visible(oferta, controlesVisibles, SystemClock.elapsedRealtime())
            _estado.update {
                it.copy(posicionMs = pos, duracionMs = dur, bufferMs = reproductor.bufferedPosition, oferta = oferta, ofertaVisible = visible)
            }
            if (oferta is Oferta.Siguiente && oferta.segundos == 0 && reproductor.isPlaying) siguiente()
            delay(500)
        }
    }

    /** «Audio del anime», leído al abrir: decide la pista con la que empieza un anime. */
    private var audioAnime = AudioDelAnime.JAPONES

    /**
     * Lo que decodifica el móvil (sin 4K ni Dolby Vision tras un fallo del decodificador), la «Calidad automática» y el
     * «Audio del anime».
     */
    private suspend fun preferenciasFuentes(): Preferencias {
        val ajustes = runCatching { almacenPreferencias.preferencias.first() }.getOrNull()
        val calidad = ajustes?.calidadAutomatica ?: CalidadAutomatica.EQUILIBRADA
        ajustes?.let { audioAnime = it.audioAnime }
        return (if (prudente) CapacidadesAparato.prudentes(calidad) else CapacidadesAparato.preferencias(calidad)).con(audioAnime)
    }

    // Al final: todo lo de arriba ya está inicializado.
    init {
        reproduccion.poner(reproductor)
        reproductor.addListener(oyente)
        empezar()
        viewModelScope.launch { vigilar() }
        viewModelScope.launch { runCatching { almacenPreferencias.preferencias.first().audioAnime }.getOrNull()?.let { audioAnime = it } }
        viewModelScope.launch {
            runCatching { almacenPreferencias.preferencias.first().ajusteImagen }.getOrNull()
                ?.let { a -> _estado.update { it.copy(ajusteImagen = a) } }
        }
    }

    override fun onCleared() {
        reproductor.removeListener(oyente)
        principal.removeCallbacksAndMessages(null)
        reproduccion.poner(null)
        reproductor.release()
    }

    companion object {
        const val SALTO = 10_000L
        const val NINGUNO = "ninguno"
        /** Lo que dura a la vista una línea de aviso («Enlace descartado»). */
        private const val AVISO_MS = 4_000L
        /** En el registro: de dónde salen los saltos de cada vídeo (`adb logcat -s BalooTV-saltos`). */
        private const val ETIQUETA_SALTOS = "BalooTV-saltos"
        /** En el registro: lo que dicen las pistas de audio de la fuente que suena (`adb logcat -s BalooTV-idioma`). */
        private const val ETIQUETA_IDIOMA = "BalooTV-idioma"
        /** En el registro: la fuente que no saca imagen (`adb logcat -s BalooTV-arranque`). */
        private const val TAG_ARRANQUE = "BalooTV-arranque"
        private const val EXTERNO = "externo:"
        private val ILEGIBLE = setOf(
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        )
        private val DECODIFICADOR = setOf(
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        )
    }
}
