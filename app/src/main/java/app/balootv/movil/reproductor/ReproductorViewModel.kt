package app.balootv.movil.reproductor

import app.balootv.cerebro.addons.FallosFuentes
import android.content.Context
import android.net.Uri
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
import app.balootv.cerebro.fuentes.Candidato
import app.balootv.cerebro.fuentes.Eleccion
import app.balootv.cerebro.fuentes.LineasFuente
import app.balootv.cerebro.fuentes.Preferencias
import app.balootv.cerebro.fuentes.Puntuado
import app.balootv.cerebro.fuentes.IntentosFuente
import app.balootv.cerebro.fuentes.TextoSinCastellano
import app.balootv.cerebro.fuentes.TextoSinEleccion
import app.balootv.cerebro.reproduccion.Avance
import app.balootv.cerebro.reproduccion.ClienteIntroDb
import app.balootv.cerebro.reproduccion.ClienteOpenSubtitles
import app.balootv.cerebro.reproduccion.EleccionPistas
import app.balootv.cerebro.reproduccion.EtiquetaPista
import app.balootv.cerebro.reproduccion.Oferta
import app.balootv.cerebro.reproduccion.OpcionesSubtitulos
import app.balootv.cerebro.reproduccion.Pista
import app.balootv.cerebro.reproduccion.Saltos
import app.balootv.cerebro.reproduccion.SubtituloExterno
import app.balootv.cerebro.reproduccion.Subtitulos
import app.balootv.cerebro.reproduccion.SubtitulosCastellano
import app.balootv.cerebro.servicio.Resolucion
import app.balootv.movil.tmdb.DatosFuentes
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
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
    /** [causa] en llano; [cambiar]: hay otras fuentes que probar. */
    data class Fallo(val causa: String, val cambiar: Boolean) : Fase
}

/** Una opción de la hoja de audio o de subtítulos. */
data class Opcion(val clave: String, val texto: String, val elegida: Boolean)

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
    /** La línea de la fuente que suena («4K HDR10 · Castellano AC-3»). */
    val fuente: String? = null,
    /** Las fuentes para «Cambiar fuente», sin repetir la misma publicación. */
    val fuentes: List<Puntuado> = emptyList(),
    /** La URL del addon de la que suena, para marcarla en «Cambiar fuente». */
    val urlFuente: String? = null,
    /** El nombre del servicio en uso, para «En TorBox» / «Aún no está en Real-Debrid». */
    val servicio: String = "TorBox",
    /** Sin castellano: la versión original en caché que se puede ofrecer (con subtítulos en castellano). */
    val vose: List<Puntuado> = emptyList(),
    /** Los subtítulos a mano: positivo, más tarde; negativo, antes (`DesfaseSubtitulos`). */
    val desfaseSubtitulosMs: Long = 0,
    /** Cómo llena la imagen la pantalla (`AjusteImagen`); el último elegido, para todo lo que se vea. */
    val ajusteImagen: AjusteImagen = AjusteImagen.AJUSTAR,
)

/**
 * La reproducción de una [PeticionReproduccion]: busca la fuente con el motor de `:cerebro` si no viene elegida, la
 * resuelve en el servicio, la reproduce con el motor de la tele (los AAR de `app/libs`), pone el audio en castellano y
 * sus subtítulos, ofrece saltar la intro y el siguiente episodio, y cuenta el progreso a [Seguimiento].
 */
@OptIn(UnstableApi::class)
@HiltViewModel
class ReproductorViewModel @Inject constructor(
    @ApplicationContext private val contexto: Context,
    private val estadoGuardado: SavedStateHandle,
    private val motor: MotorFuentes,
    private val datosFuentes: DatosFuentes,
    private val openSubtitles: ClienteOpenSubtitles,
    private val introDb: ClienteIntroDb,
    private val seguimiento: Seguimiento,
    private val buscadorSiguiente: BuscadorSiguiente,
    private val reproduccion: Reproduccion,
    @Named("video") private val http: OkHttpClient,
    private val claveServicio: ClaveServicio,
    private val almacenPreferencias: AlmacenPreferencias,
) : ViewModel() {

    var peticion: PeticionReproduccion = PeticionReproduccion.desdeJson(
        checkNotNull(estadoGuardado.get<String>(PeticionReproduccion.EXTRA)) { "Falta la petición" },
    )
        private set

    private val _estado = MutableStateFlow(EstadoReproductor(peticion.titulo, peticion.subtitulo, peticion.fondo, servicio = nombreServicio()))
    val estado: StateFlow<EstadoReproductor> = _estado.asStateFlow()

    val reproductor: ExoPlayer = crearReproductor()

    private var hallazgo: Hallazgo? = null
    /** Lo que se buscó y con qué preferencias: el salto solo de fuente vuelve a elegir con ello. */
    private var busquedaHecha: Busqueda? = null
    private var preferenciasHechas: Preferencias? = null
    private var elegido: Candidato? = null
    /** La línea de la fuente tal como la da el motor; arriba se enseña con el audio de la pista que suena. */
    private var lineaFuente: String? = null
    private var urlAddon: String? = peticion.urlAddon
    private var saltos = Saltos()
    private var externos: List<SubtituloExterno> = emptyList()
    private var pistasPuestas = false

    /** Lo lee el hilo del reproductor en cada fotograma de subtítulos ([RenderizadoresConDesfase]). */
    @Volatile private var desfaseMs = 0L
    private var descartadoSiguiente = false
    private var renovadoEn = 0L

    /**
     * El vídeo puesto, con sus subtítulos de fuera. `currentMediaItem` no vale para renovar el enlace: con
     * [FuentesConDesfase] el reproductor solo ve el vídeo sin los subtítulos de fuera, y se perderían.
     */
    private var itemPuesto: MediaItem? = null
    private var empezado = false
    private var carga: Job? = null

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

    private fun empezar(fuente: Puntuado? = null) {
        val automatica = fuente == null || saltando
        saltando = false
        // Una renovación del enlace de la fuente de antes no pisa la nueva.
        aparte?.cancel()
        aparte = null
        carga?.cancel()
        pistasPuestas = false
        empezado = false
        descartadoSiguiente = false
        // Otra fuente u otro episodio es otro vídeo: los subtítulos a mano vuelven a cero.
        desfaseMs = 0
        reproductor.stop()
        _estado.update {
            it.copy(
                titulo = peticion.titulo, subtitulo = peticion.subtitulo, fondo = peticion.fondo,
                fase = if (fuente == null && urlAddon == null && peticion.ficheroLocal == null) Fase.Buscando else Fase.Preparando,
                oferta = Oferta.Ninguna, posicionMs = 0, duracionMs = 0, audios = emptyList(), subtitulos = emptyList(),
                desfaseSubtitulosMs = 0,
            )
        }
        carga = viewModelScope.launch {
            // De una serie sin «siguiente» dicho por quien la abrió, se busca aquí para la cuenta atrás.
            // Lo descargado se ve suelto: sin red no se sabría buscar el siguiente.
            peticion.episodio?.takeIf { peticion.siguiente == null && peticion.ficheroLocal == null }?.let { e ->
                runCatching { buscadorSiguiente.despues(peticion, e) }.getOrNull()?.let { peticion = peticion.copy(siguiente = it) }
            }
            val p = peticion
            val subs = async {
                p.subtituloLocal?.let { listOf(SubtituloExterno("local", Uri.fromFile(File(it)).toString(), "spa")) }
                    ?: openSubtitles.buscar(p.imdb, p.episodio?.temporada, p.episodio?.episodio)
            }
            val pasos = async { introDb.saltos(p.imdb, p.episodio?.temporada, p.episodio?.episodio) }
            val guardado = async { if (p.posicionMs != null) null else runCatching { seguimiento.progresoGuardado(p) }.getOrNull() }

            val url: String = p.ficheroLocal?.let { Uri.fromFile(File(it)).toString() } ?: run {
                if (fuente != null) {
                    elegido = fuente.candidato
                    urlAddon = fuente.candidato.enlace?.url
                    lineaFuente = fuente.linea
                    _estado.update { it.copy(fuente = fuente.linea, urlFuente = urlAddon) }
                } else if (urlAddon == null) {
                    val busqueda = datosFuentes.busqueda(p)
                    val pref = if (prudente) CapacidadesAparato.prudentes() else CapacidadesAparato.preferencias()
                    val h = motor.buscar(busqueda, pref, p.bingeGroup)
                    hallazgo = h
                    intentos = IntentosFuente(claveServicio.actuales().orden)
                    busquedaHecha = busqueda
                    preferenciasHechas = pref
                    val mejor = (h.eleccion as? Eleccion.Elegido)?.mejor?.candidato?.enlace?.url
                    _estado.update { it.copy(fuentes = LineasFuente.sinRepetir(h.eleccion.lista, mejor)) }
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
                                    FallosFuentes.texto(h.fallos)
                                else -> TextoSinEleccion.de(e.motivo, nombreServicio())
                                    ?: TextoSinCastellano.de(p.titulo, null, e.motivo).let { a -> "${a.titulo}. ${a.texto}" }
                            }
                            _estado.update { it.copy(vose = e.vose) }
                            fallar(causa, cambiar = e.lista.isNotEmpty())
                            return@launch
                        }
                    }
                }
                when (val r = motor.resolverUrl(urlAddon!!, elegido?.servicio)) {
                    is Resolucion.Lista -> r.url
                    Resolucion.NoEnCache -> {
                        if (automatica && saltarDeFuente(r)) return@launch
                        val causa = "Esta fuente aún no está en ${nombreServicio()}. Elige otra en «Cambiar fuente»."
                        // Una fuente elegida a mano dice su propio fallo, no el del correo de antes.
                        fallar(if (automatica) intentos.textoFinal(causa, r) else causa, cambiar = true)
                        return@launch
                    }
                    is Resolucion.Fallo -> {
                        // Sin red no se salta; un fallo de la cuenta salta al siguiente servicio (IntentosFuente); el
                        // bloqueo por correo de AllDebrid y el vídeo de error, al enlace siguiente.
                        if (automatica && saltarDeFuente(r)) return@launch
                        fallar(if (automatica) intentos.textoFinal(r.causa, r) else r.causa, cambiar = _estado.value.fuentes.size > 1)
                        return@launch
                    }
                }
            }

            // Sin red (lo descargado) nada de esto debe hacer esperar.
            saltos = withTimeoutOrNull(2_500) { pasos.await() } ?: Saltos()
            externos = withTimeoutOrNull(2_500) { subs.await() } ?: emptyList()
            reproducir(url, p.posicionMs, withTimeoutOrNull(3_000) { guardado.await() })
        }
    }

    /** Empieza en [inicioMs] o, si no se sabe, en el [progreso] guardado (en %), que se convierte al saber la duración. */
    private fun reproducir(url: String, inicioMs: Long?, progreso: Double?) {
        val p = peticion
        val castellano = SubtitulosCastellano.opciones(emptyList(), externos).completoExterno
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
                listOfNotNull(
                    castellano?.let {
                        MediaItem.SubtitleConfiguration.Builder(Uri.parse(it.url))
                            .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                            .setLanguage("es")
                            .setLabel("Castellano (OpenSubtitles)")
                            .setId(EXTERNO + it.id)
                            .build()
                    },
                ),
            )
            .build()
        itemPuesto = item
        if (inicioMs != null && inicioMs > 0) reproductor.setMediaItem(item, inicioMs) else reproductor.setMediaItem(item)
        progresoPendiente = progreso
        reproductor.prepare()
        reproductor.playWhenReady = true
        _estado.update { it.copy(fase = Fase.Preparando) }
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

    private fun fallar(causa: String, cambiar: Boolean) {
        _estado.update { it.copy(fase = Fase.Fallo(causa, cambiar), cargando = false, reproduciendo = false) }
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
        saltos = Saltos()
        externos = emptyList()
        progresoPendiente = null
        _estado.value = EstadoReproductor(nueva.titulo, nueva.subtitulo, nueva.fondo)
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
        _estado.update { it.copy(oferta = Oferta.Ninguna) }
    }

    fun siguiente() {
        val s = peticion.siguiente ?: return
        guardarPunto(final = true)
        aparte?.cancel()
        aparte = viewModelScope.launch {
            val despues = runCatching { buscadorSiguiente.despues(peticion, s) }.getOrNull()
            val grupo = elegido?.bingeGroup ?: peticion.bingeGroup
            peticion = peticion.paraEpisodio(s, despues).copy(bingeGroup = grupo)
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
        // Fuera del ciclo del ViewModel: salir no debe cortar la subida.
        kotlinx.coroutines.GlobalScope.launch {
            runCatching { if (final) seguimiento.parar(p, progreso) else seguimiento.pausar(p, progreso) }
        }
    }

    // ── Reproductor ─────────────────────────────────────────────────────────────────────────────────────────────

    private fun crearReproductor(): ExoPlayer {
        // ffmpeg solo para lo que el móvil no decodifica (DTS, TrueHD…): primero los decodificadores del aparato. La
        // imagen MPEG-4 Parte 2 (DivX, Xvid) la decodifica siempre la app (RenderizadorMpeg4).
        val renderizadores = RenderizadoresConDesfase(contexto) { desfaseMs }
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)
        val red = OkHttpDataSource.Factory(http).setUserAgent(ModuloReproductor.AGENTE)
        val datos = DefaultDataSource.Factory(contexto, red)
        return ExoPlayer.Builder(contexto, renderizadores)
            // Los subtítulos de fuera saltan con el desfase de los subtítulos a mano: al saltar no se pierden.
            // En los AVI, el sonido con los tiempos de FFmpeg (ExtractoresAvi): el de Media3 iba casi medio segundo
            // adelantado en los DivX.
            .setMediaSourceFactory(FuentesConDesfase(DefaultMediaSourceFactory(datos, ExtractoresAvi()), datos) { desfaseMs })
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
                if (!empezado) {
                    // El «empezar» de Trakt lo manda onIsPlayingChanged, que llega justo después.
                    empezado = true
                    _estado.update { it.copy(fase = Fase.Reproduciendo) }
                }
            }
            if (playbackState == Player.STATE_ENDED) {
                if (peticion.siguiente != null && !descartadoSiguiente) siguiente() else guardarPunto(final = true)
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            ponerPistas(tracks)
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
                            reproductor.setMediaItem(item, pos)
                            reproductor.prepare()
                            reproductor.play()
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
                when (TrasFalloImagen.accion(alto, dv, prudente, peticion.ficheroLocal != null)) {
                    TrasFalloImagen.Accion.PRUDENTE -> {
                        prudente = true
                        peticion = peticion.copy(posicionMs = pos, bingeGroup = null)
                        urlAddon = null
                        hallazgo = null
                        elegido = null
                        lineaFuente = null
                        _estado.update { it.copy(fuente = null, urlFuente = null, fuentes = emptyList()) }
                        empezar()
                        return
                    }
                    TrasFalloImagen.Accion.OTRA_FUENTE -> {
                        if (saltarDeFuente(Resolucion.Fallo("El móvil no puede con el vídeo"))) return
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
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED -> "Este móvil no puede reproducir el vídeo de esta fuente."
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED -> "El archivo de esta fuente está dañado o no se puede leer."
        PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED -> "No se pudo abrir el sonido del móvil."
        else -> "No se pudo reproducir (${e.errorCodeName})."
    }

    /** Las pistas del vídeo: la primera vez, audio en castellano y sus subtítulos; siempre, las opciones de las hojas. */
    private fun ponerPistas(tracks: Tracks) {
        val audios = mutableListOf<Pair<Pista, Boolean>>()
        val textos = mutableListOf<Pair<Pista, Boolean>>()
        var externo: Pista? = null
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
                        if (f.id?.contains(EXTERNO) == true) externo = pista else textos += pista to grupo.isTrackSelected(i)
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

        if (!pistasPuestas && audios.isNotEmpty()) {
            pistasPuestas = true
            val texto = peticion.textoFuente ?: elegido?.texto
            val inicial = EleccionPistas.alEmpezar(audios.map { it.first }, texto, peticion.anime)
            val opciones = SubtitulosCastellano.opciones(textos.map { it.first }, externos)
            val b = reproductor.trackSelectionParameters.buildUpon()
            inicial.pista?.let { b.setOverrideForType(TrackSelectionOverride(tracks.groups[it.grupo].mediaTrackGroup, it.indice)) }
            val sub: Pista? = when (EleccionPistas.subtitulos(inicial.castellano, opciones)) {
                Subtitulos.NINGUNO -> null
                Subtitulos.FORZADOS -> opciones.forzados
                Subtitulos.CASTELLANO_INTERNO -> opciones.completoInterno
                Subtitulos.CASTELLANO_EXTERNO -> externo
            }
            if (sub == null) b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            else b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(TrackSelectionOverride(tracks.groups[sub.grupo].mediaTrackGroup, sub.indice))
            reproductor.trackSelectionParameters = b.build()
            // Si lo elegido cambia algo, onTracksChanged vuelve y corrige las marcas; si no (una sola pista de
            // audio), no vuelve: las hojas y la línea de arriba se rellenan ya aquí.
        }

        val texto = peticion.textoFuente ?: elegido?.texto
        val japones = peticion.anime && audios.size == 1
        val opcionesAudio = audios.map { (p, sel) -> Opcion("${p.grupo}:${p.indice}", EtiquetaPista.audio(p, texto, japones), sel) }
        val opciones: OpcionesSubtitulos = SubtitulosCastellano.opciones(textos.map { it.first }, externos)
        val textoActivo = !reproductor.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
        val elegida = (textos + listOfNotNull(externo?.let { it to false })).firstOrNull { it.second }?.first
            ?: externo?.takeIf { e -> textoActivo && tracks.groups[e.grupo].isTrackSelected(e.indice) }
        val opcionesSubs = buildList {
            add(Opcion(NINGUNO, "Sin subtítulos", !textoActivo || elegida == null))
            opciones.forzados?.let { add(Opcion("${it.grupo}:${it.indice}", "Forzados en castellano", textoActivo && elegida == it)) }
            opciones.completoInterno?.let { add(Opcion("${it.grupo}:${it.indice}", "Castellano", textoActivo && elegida == it)) }
            opciones.otrosInternos.forEachIndexed { n, it ->
                add(Opcion("${it.grupo}:${it.indice}", "Castellano (pista ${n + 2})", textoActivo && elegida == it))
            }
            externo?.let { add(Opcion("${it.grupo}:${it.indice}", "Castellano (OpenSubtitles)", textoActivo && elegida == it)) }
        }
        val suena = audios.firstOrNull { it.second }?.first?.let { EtiquetaPista.corta(it, texto, japones) }
        _estado.update {
            it.copy(
                audios = opcionesAudio, subtitulos = opcionesSubs,
                fuente = lineaFuente?.let { l -> LineasFuente.conAudio(l, suena) } ?: it.fuente,
            )
        }
    }

    /** Cada medio segundo: posición, búfer y el botón que toca (saltar intro, siguiente episodio). */
    private suspend fun vigilar() {
        while (viewModelScope.isActive) {
            val dur = reproductor.duration.takeIf { it != C.TIME_UNSET } ?: 0
            val pos = reproductor.currentPosition
            val oferta = if (empezado) Avance.oferta(pos, dur, saltos, peticion.siguiente != null, descartadoSiguiente) else Oferta.Ninguna
            _estado.update { it.copy(posicionMs = pos, duracionMs = dur, bufferMs = reproductor.bufferedPosition, oferta = oferta) }
            if (oferta is Oferta.Siguiente && oferta.segundos == 0 && reproductor.isPlaying) siguiente()
            delay(500)
        }
    }

    // Al final: todo lo de arriba ya está inicializado.
    init {
        reproduccion.poner(reproductor)
        reproductor.addListener(oyente)
        empezar()
        viewModelScope.launch { vigilar() }
        viewModelScope.launch {
            runCatching { almacenPreferencias.preferencias.first().ajusteImagen }.getOrNull()
                ?.let { a -> _estado.update { it.copy(ajusteImagen = a) } }
        }
    }

    override fun onCleared() {
        reproductor.removeListener(oyente)
        reproduccion.poner(null)
        reproductor.release()
    }

    companion object {
        const val SALTO = 10_000L
        const val NINGUNO = "ninguno"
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
