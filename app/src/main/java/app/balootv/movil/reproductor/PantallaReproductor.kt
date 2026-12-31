package app.balootv.movil.reproductor

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import app.balootv.cerebro.reproduccion.AjusteImagen
import app.balootv.cerebro.reproduccion.FrasesPistas
import app.balootv.cerebro.reproduccion.Oferta
import app.balootv.cerebro.reproduccion.SiguienteSolo
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.dominio.TerminaALas
import app.balootv.movil.ui.componentes.BotonPrincipal
import app.balootv.movil.ui.componentes.BotonSecundario
import app.balootv.movil.ui.componentes.Escena
import app.balootv.movil.ui.componentes.Icono
import app.balootv.movil.ui.componentes.Iconos
import app.balootv.movil.ui.componentes.translucido
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.Movimiento
import app.balootv.movil.ui.tema.Texto
import app.balootv.cerebro.reproduccion.PanelAbierto
import kotlinx.coroutines.delay
import java.time.LocalTime

private enum class Ajuste { BRILLO, VOLUMEN }

/**
 * El reproductor táctil (Cristal §5, «Reproductor»): el vídeo a pantalla completa y, al tocar, los controles sobre un
 * velo. Un toque enseña u oculta; doble toque a un lado salta 10 s; arrastrar arriba y abajo en la mitad izquierda
 * cambia el brillo y en la derecha el volumen (lejos de los bordes, que son del sistema); pellizcar pasa de Ajustar a
 * Rellenar y vuelta (`AjusteImagen`). El candado deja la pantalla sin gestos.
 */
@OptIn(UnstableApi::class)
@Composable
fun PantallaReproductor(
    vm: ReproductorViewModel,
    onSalir: () -> Unit,
    onPantallaEncendida: (Boolean) -> Unit,
    /** «Ir a Fuentes» del aviso sin castellano: cierra el reproductor y abre Ajustes › Fuentes. */
    onFuentes: () -> Unit = onSalir,
) {
    val e by vm.estado.collectAsStateWithLifecycle()
    val contexto = LocalContext.current
    val densidad = LocalDensity.current
    var controles by remember { mutableStateOf(true) }
    var bloqueado by remember { mutableStateOf(false) }
    var candado by remember { mutableStateOf(false) }
    var toques by remember { mutableIntStateOf(0) }
    // Dónde acaba la cabecera de los controles, para que no se monten en ella los subtítulos de arriba.
    var finCabecera by remember { mutableIntStateOf(0) }
    var salto by remember { mutableStateOf<Gestos.Lado?>(null) }
    var saltos by remember { mutableIntStateOf(0) }
    var ajuste by remember { mutableStateOf<Ajuste?>(null) }
    var nivel by remember { mutableFloatStateOf(0f) }
    // Atada al episodio: si se pasa al siguiente con una hoja abierta, se cierra sola.
    var hojaAbierta by remember { mutableStateOf(PanelAbierto<HojaReproductor>()) }
    val hoja = hojaAbierta.en(e.cambiosEpisodio)
    fun ponerHoja(h: HojaReproductor?) {
        hojaAbierta = if (h == null) hojaAbierta.cerrar() else hojaAbierta.abrir(h, vm.estado.value.cambiosEpisodio)
    }
    // El modo de imagen recién cambiado con el pellizco, a la vista un momento; [cambiosImagen] reinicia la espera.
    var avisoImagen by remember { mutableStateOf<AjusteImagen?>(null) }
    var cambiosImagen by remember { mutableIntStateOf(0) }
    val ajusteImagen = rememberUpdatedState(e.ajusteImagen)

    // «¿Sigues viendo?» ocupa la pantalla entera, también con el candado puesto: solo se sigue o se sale.
    val pregunta = (e.oferta as? Oferta.SiguesViendo).takeIf { e.fase is Fase.Reproduciendo }
    LaunchedEffect(pregunta != null) { if (pregunta != null) controles = false }
    LaunchedEffect(e.terminado) { if (e.terminado) onSalir() }
    // Cada toque dice que hay alguien delante.
    LaunchedEffect(toques) { if (toques > 0) vm.sigoAhi() }

    // Atrás cierra la hoja; si corre la cuenta del siguiente, la cancela; si no, sale.
    BackHandler {
        when {
            pregunta != null -> onSalir()
            e.eligiendo != null -> vm.dejarDeElegir()
            hoja != null -> ponerHoja(null)
            !bloqueado && vm.cancelarSiguiente() -> Unit
            else -> onSalir()
        }
    }
    val conHoja = hoja != null || e.eligiendo != null
    LaunchedEffect(conHoja) { vm.hojaAbierta(conHoja) }
    // Con el vídeo terminado y la cuenta en marcha, la pantalla tampoco se apaga: va a empezar el siguiente.
    val pasaraSolo = (e.oferta as? Oferta.Siguiente)?.restanteS != null && e.posicionMs >= e.duracionMs - 1_000
    val encendida = e.reproduciendo || e.cargando || pasaraSolo || pregunta != null
    LaunchedEffect(encendida) { onPantallaEncendida(encendida) }

    // Los controles se esconden solos a los 3,5 s mientras suena y no se toca nada.
    LaunchedEffect(controles, e.reproduciendo, toques, hoja, conHoja) {
        if (controles && e.reproduciendo && !conHoja) {
            delay(3_500)
            controles = false
        }
    }
    // Con los controles a la vista vuelve el botón de saltar, que se va solo a los 10 s.
    LaunchedEffect(controles, bloqueado) { vm.controlesVisibles(controles && !bloqueado) }
    LaunchedEffect(candado, toques) { if (candado) { delay(2_500); candado = false } }
    LaunchedEffect(salto, saltos) { if (salto != null) { delay(650); salto = null; saltos = 0 } }
    LaunchedEffect(ajuste, nivel) { if (ajuste != null) { delay(900); ajuste = null } }
    LaunchedEffect(avisoImagen, cambiosImagen) { if (avisoImagen != null) { delay(1_200); avisoImagen = null } }

    val audio = remember { contexto.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val actividad = contexto as? Activity
    val margen = with(densidad) { 40.dp.toPx() }
    val brillo = rememberUpdatedState(actividad)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { c ->
                PlayerView(c).apply {
                    useController = false
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    setKeepContentOnPlayerReset(true)
                    resizeMode = modoVista(e.ajusteImagen)
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    player = vm.reproductor
                    // Subtítulos propios en vez de los del PlayerView, que se ocultan: así se quita la propaganda. Van
                    // encima, no dentro del marco del vídeo: al rellenar, el marco se sale de la pantalla y los
                    // subtítulos se irían con él. Se ciñen a la parte del vídeo que se ve.
                    subtitleView?.let { suyos ->
                        suyos.visibility = View.GONE
                        val nuestros = SubtitleView(c)
                        val marco = suyos.parent as View
                        overlayFrameLayout?.addView(
                            nuestros,
                            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
                        )
                        marco.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
                            val v = AjusteImagen.Caja(l.toDouble(), t.toDouble(), (r - l).toDouble(), (b - t).toDouble())
                                .visible(width.toDouble(), height.toDouble())
                            val lp = nuestros.layoutParams as FrameLayout.LayoutParams
                            val nuevos = intArrayOf(v.x.toInt(), v.y.toInt(), (width - v.x - v.ancho).toInt(), (height - v.y - v.alto).toInt())
                            if (nuevos.contentEquals(intArrayOf(lp.leftMargin, lp.topMargin, lp.rightMargin, lp.bottomMargin))) return@addOnLayoutChangeListener
                            lp.setMargins(nuevos[0], nuevos[1], nuevos[2], nuevos[3])
                            nuestros.post { nuestros.layoutParams = lp }
                        }
                        val oyente = SubtitulosSinPublicidad(nuestros)
                        vm.reproductor.addListener(oyente)
                        tag = oyente
                    }
                }
            },
            update = { pv ->
                pv.resizeMode = modoVista(e.ajusteImagen)
                (pv.tag as? SubtitulosSinPublicidad)?.cabecera = if (controles && !bloqueado && e.fase is Fase.Reproduciendo) finCabecera else 0
            },
            onRelease = { pv -> (pv.tag as? Player.Listener)?.let(vm.reproductor::removeListener) },
            modifier = Modifier.fillMaxSize(),
        )

        // Antes de que haya imagen: la escena de la carátula, como en la ficha.
        if (e.fase !is Fase.Reproduciendo) {
            Escena(e.fondo, Modifier.fillMaxSize())
        }

        // Los gestos, debajo de los controles.
        Box(
            Modifier
                .fillMaxSize()
                // El pellizco va primero y mira antes que nadie: con dos dedos se queda el gesto, y el toque y el
                // arrastre de brillo y volumen, que ven los cambios ya consumidos, no hacen nada.
                .pointerInput(bloqueado) {
                    if (bloqueado) return@pointerInput
                    awaitEachGesture {
                        var inicial = 0f
                        var hecho = false
                        do {
                            val evento = awaitPointerEvent(PointerEventPass.Initial)
                            val dedos = evento.changes.filter { it.pressed }
                            if (dedos.size >= 2) {
                                val distancia = (dedos[0].position - dedos[1].position).getDistance()
                                if (inicial <= 0f) {
                                    inicial = distancia
                                } else if (!hecho && distancia > 0f) {
                                    AjusteImagen.pellizco(ajusteImagen.value, distancia / inicial)?.let { nuevo ->
                                        vm.elegirImagen(nuevo)
                                        avisoImagen = nuevo
                                        cambiosImagen++
                                        hecho = true
                                    }
                                }
                                evento.changes.forEach { it.consume() }
                            } else {
                                // Al levantar un dedo, el par siguiente empieza de cero (no se compara con el de antes).
                                inicial = 0f
                            }
                        } while (evento.changes.any { it.pressed })
                    }
                }
                .pointerInput(bloqueado) {
                    detectTapGestures(
                        onTap = {
                            toques++
                            if (bloqueado) candado = true else controles = !controles
                        },
                        onDoubleTap = { p ->
                            if (bloqueado || e.fase !is Fase.Reproduciendo) return@detectTapGestures
                            val lado = Gestos.lado(p.x, size.width.toFloat())
                            vm.saltar(if (lado == Gestos.Lado.IZQUIERDA) -ReproductorViewModel.SALTO else ReproductorViewModel.SALTO)
                            saltos = if (salto == lado) saltos + 1 else 1
                            salto = lado
                        },
                    )
                }
                .pointerInput(bloqueado) {
                    if (bloqueado) return@pointerInput
                    var valido = false
                    detectVerticalDragGestures(
                        onDragStart = { p ->
                            valido = Gestos.arrastreValido(p.x, p.y, size.width.toFloat(), size.height.toFloat(), margen)
                            if (!valido) return@detectVerticalDragGestures
                            vm.sigoAhi()
                            if (Gestos.lado(p.x, size.width.toFloat()) == Gestos.Lado.IZQUIERDA) {
                                ajuste = Ajuste.BRILLO
                                nivel = brilloActual(brillo.value)
                            } else {
                                ajuste = Ajuste.VOLUMEN
                                nivel = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() /
                                    audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                            }
                        },
                        onVerticalDrag = { cambio, dy ->
                            if (!valido) return@detectVerticalDragGestures
                            cambio.consume()
                            nivel = Gestos.nivel(nivel, dy, size.height.toFloat())
                            when (ajuste) {
                                Ajuste.BRILLO -> brillo.value?.window?.let { w ->
                                    w.attributes = w.attributes.apply { screenBrightness = nivel.coerceAtLeast(0.01f) }
                                }
                                Ajuste.VOLUMEN -> {
                                    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, (nivel * max).toInt(), 0)
                                }
                                null -> Unit
                            }
                        },
                    )
                },
        )

        if (e.cargando && e.fase is Fase.Reproduciendo) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(48.dp), color = Colores.Texto)
        }

        // Doble toque: «−10 s» o «+10 s» en su lado.
        salto?.let { lado ->
            val texto = (if (lado == Gestos.Lado.IZQUIERDA) "−" else "+") + Frases.formatos.enSegundos(10 * saltos)
            Box(
                Modifier.align(if (lado == Gestos.Lado.IZQUIERDA) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 72.dp)
                    .translucido(CircleShape)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icono(if (lado == Gestos.Lado.IZQUIERDA) Iconos.Atrasar else Iconos.Adelantar, null)
                    Texto(texto, estilo = MaterialTheme.typography.titleMedium)
                }
            }
        }

        // Brillo o volumen mientras se arrastra.
        ajuste?.let { a ->
            Row(
                Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 24.dp)
                    .translucido(CircleShape).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icono(if (a == Ajuste.BRILLO) Iconos.Brillo else Iconos.Volumen, if (a == Ajuste.BRILLO) Frases.reproductor.brillo else Frases.reproductor.volumen)
                LinearProgressIndicator(
                    progress = { nivel },
                    modifier = Modifier.width(160.dp),
                    color = Colores.Texto,
                    trackColor = Colores.Texto3,
                    drawStopIndicator = {},
                )
            }
        }

        // El modo de imagen tras pellizcar.
        avisoImagen?.let { a ->
            Row(
                Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 24.dp)
                    .translucido(CircleShape).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icono(Iconos.Imagen, null)
                Texto(a.nombre, estilo = MaterialTheme.typography.titleMedium)
            }
        }

        // Controles.
        AnimatedVisibility(
            visible = controles && !bloqueado && e.fase is Fase.Reproduciendo,
            enter = fadeIn(Movimiento.transicion()),
            exit = fadeOut(Movimiento.transicion()),
        ) {
            Controles(
                e = e,
                onSalir = onSalir,
                onAlternar = { vm.alternar(); toques++ },
                onSaltar = { vm.saltar(it); toques++ },
                onIrA = { vm.irA(it); toques++ },
                onArrastrar = vm::arrastrando,
                onHoja = { ponerHoja(it) },
                onBloquear = { bloqueado = true; controles = false },
                onCabecera = { finCabecera = it },
            )
        }

        // Candado: con la pantalla bloqueada, un toque lo enseña.
        AnimatedVisibility(
            visible = bloqueado && candado,
            enter = fadeIn(Movimiento.transicion()),
            exit = fadeOut(Movimiento.transicion()),
            modifier = Modifier.align(Alignment.CenterStart).windowInsetsPadding(WindowInsets.safeDrawing).padding(24.dp),
        ) {
            FilledIconButton(
                onClick = { bloqueado = false; candado = false; controles = true },
                modifier = Modifier.size(56.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Colores.Elegido, contentColor = Colores.SobreElegido),
            ) { Icono(Iconos.Desbloquear, Frases.reproductor.desbloquear, color = Colores.SobreElegido) }
        }

        // Saltar intro o créditos / siguiente episodio, abajo a la derecha (por encima de la barra si está a la vista).
        if (e.fase is Fase.Reproduciendo && !bloqueado) {
            OfertaReproductor(
                oferta = e.oferta,
                visible = e.ofertaVisible,
                onPulsar = vm::ofertaPulsada,
                onCancelar = { vm.cancelarSiguiente() },
                modifier = Modifier.align(Alignment.BottomEnd).windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(end = 24.dp, bottom = if (controles) 112.dp else 32.dp),
            )
        }

        // La fuente que eligió la app no trae castellano y no queda otra segura: un momento a la vista al saberse
        // y después solo con los controles, como los botones de saltar.
        if (e.fase is Fase.Reproduciendo && !bloqueado) {
            AvisoIdiomaReproductor(
                texto = e.avisoIdioma,
                controles = controles,
                onCambiar = { ponerHoja(HojaReproductor.FUENTES) },
                onDescartar = vm::descartarAvisoIdioma,
                modifier = Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 72.dp, start = 24.dp, end = 24.dp),
            )
        }

        when (val f = e.fase) {
            Fase.Buscando, Fase.Preparando -> Espera(e, f == Fase.Buscando, onSalir)
            is Fase.Fallo -> Fallo(
                e, f, onReintentar = vm::reintentar, onCambiar = { ponerHoja(HojaReproductor.FUENTES) }, onSalir = onSalir,
                onFuentes = onFuentes,
                onVose = e.vose.firstOrNull()?.let { v -> { vm.cambiarFuente(v) } },
            )
            Fase.Reproduciendo -> Unit
        }

        // «Enlace descartado»: una línea arriba, también sobre la espera del enlace siguiente.
        AnimatedVisibility(
            visible = e.aviso != null && hoja != HojaReproductor.FUENTES,
            enter = fadeIn(Movimiento.transicion()),
            exit = fadeOut(Movimiento.transicion()),
            modifier = Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 24.dp, start = 24.dp, end = 24.dp),
        ) {
            var ultimo by remember { mutableStateOf("") }
            e.aviso?.let { ultimo = it }
            Texto(
                ultimo, estilo = MaterialTheme.typography.titleMedium,
                modifier = Modifier.translucido(CircleShape, conTexto = true).padding(horizontal = 16.dp, vertical = 10.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }

        pregunta?.let { SiguesViendo(e.siguiente, it.restanteS, vm::seguirViendo, onSalir) }

        HojasReproductor(
            hoja = hoja,
            e = e,
            onCerrar = { ponerHoja(null) },
            onAudio = { vm.elegirAudio(it); ponerHoja(null) },
            onSubtitulos = { vm.elegirSubtitulos(it); ponerHoja(null) },
            onFuente = { vm.cambiarFuente(it); ponerHoja(null) },
            onReintentarLista = vm::reintentarLista,
            onDescartar = { if (vm.descartarEnlace(it)) ponerHoja(null) },
            onAdelantar = vm::adelantarSubtitulos,
            onRetrasar = vm::retrasarSubtitulos,
            onRestablecer = vm::restablecerSubtitulos,
            onImagen = { vm.elegirImagen(it); ponerHoja(null) },
            onSiguiente = vm::elegirDelSiguiente,
            onDejarSiguiente = vm::dejarDeElegir,
        )
    }
}

@OptIn(UnstableApi::class)
private fun modoVista(a: AjusteImagen): Int = when (a) {
    AjusteImagen.AJUSTAR -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    AjusteImagen.RELLENAR -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    AjusteImagen.ESTIRAR -> AspectRatioFrameLayout.RESIZE_MODE_FILL
}

private fun brilloActual(a: Activity?): Float {
    val propio = a?.window?.attributes?.screenBrightness ?: -1f
    if (propio >= 0) return propio
    val sistema = runCatching { Settings.System.getInt(a?.contentResolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrDefault(128)
    return (sistema / 255f).coerceIn(0f, 1f)
}

@Composable
private fun Controles(
    e: EstadoReproductor,
    onSalir: () -> Unit,
    onAlternar: () -> Unit,
    onSaltar: (Long) -> Unit,
    onIrA: (Long) -> Unit,
    onArrastrar: (Boolean) -> Unit,
    onHoja: (HojaReproductor) -> Unit,
    onBloquear: () -> Unit,
    onCabecera: (Int) -> Unit,
) {
    val velo = MaterialTheme.colorScheme.scrim
    Box(Modifier.fillMaxSize()) {
        // Velo arriba y abajo para leer sobre cualquier imagen.
        Box(Modifier.fillMaxWidth().height(140.dp).align(Alignment.TopCenter).background(Brush.verticalGradient(listOf(velo, Color.Transparent))))
        Box(Modifier.fillMaxWidth().height(180.dp).align(Alignment.BottomCenter).background(Brush.verticalGradient(listOf(Color.Transparent, velo))))

        Row(
            Modifier.fillMaxWidth().align(Alignment.TopCenter).onSizeChanged { onCabecera(it.height) }
                .windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onSalir) { Icono(Iconos.Atras, Frases.navegacion.volver) }
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Texto(e.titulo, estilo = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val pie = listOfNotNull(e.subtitulo, e.fuente).joinToString(" · ")
                if (pie.isNotEmpty()) Texto(pie, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (e.fuentes.size > 1 || e.buscandoFuentes || e.listaFallida) IconButton(onClick = { onHoja(HojaReproductor.FUENTES) }) { Icono(Iconos.CambiarFuente, Frases.ficha.cambiarEnlace) }
            IconButton(onClick = { onHoja(HojaReproductor.IMAGEN) }) { Icono(Iconos.Imagen, AjusteImagen.TITULO) }
            IconButton(onClick = { onHoja(HojaReproductor.AUDIO) }) {
                Icono(Iconos.Audio, Frases.reproductor.audio, color = if (e.audios.size > 1) Colores.Texto else Colores.Texto3)
            }
            IconButton(onClick = { onHoja(HojaReproductor.SUBTITULOS) }) { Icono(Iconos.Subtitulos, Frases.ajustes.subtitulos) }
        }

        Row(
            Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(40.dp),
        ) {
            IconButton(onClick = { onSaltar(-ReproductorViewModel.SALTO) }, modifier = Modifier.size(56.dp)) {
                Icono(Iconos.Atrasar, Frases.reproductor.atrasarDiez, tamano = 36.dp)
            }
            FilledIconButton(
                onClick = onAlternar,
                modifier = Modifier.size(72.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Colores.Elegido, contentColor = Colores.SobreElegido),
            ) {
                Icono(if (e.reproduciendo) Iconos.Pausa else Iconos.Reproducir, if (e.reproduciendo) Frases.reproductor.pausa else Frases.ficha.reproducir, color = Colores.SobreElegido, tamano = 36.dp)
            }
            IconButton(onClick = { onSaltar(ReproductorViewModel.SALTO) }, modifier = Modifier.size(56.dp)) {
                Icono(Iconos.Adelantar, Frases.reproductor.adelantarDiez, tamano = 36.dp)
            }
        }

        Column(
            Modifier.fillMaxWidth().align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            var arrastrando by remember { mutableStateOf<Float?>(null) }
            // Con el dedo en la barra, la cuenta del siguiente espera. Si los controles se van a medias, se suelta.
            DisposableEffect(arrastrando != null) {
                onArrastrar(arrastrando != null)
                onDispose { onArrastrar(false) }
            }
            val total = e.duracionMs.coerceAtLeast(1)
            val valor = arrastrando ?: (e.posicionMs.toFloat() / total)
            Slider(
                value = valor.coerceIn(0f, 1f),
                onValueChange = { arrastrando = it },
                onValueChangeFinished = {
                    arrastrando?.let { onIrA((it * total).toLong()) }
                    arrastrando = null
                },
                colors = SliderDefaults.colors(
                    thumbColor = Colores.Elegido,
                    activeTrackColor = Colores.Elegido,
                    inactiveTrackColor = Colores.Texto3,
                ),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                val pos = arrastrando?.let { (it * total).toLong() } ?: e.posicionMs
                Texto("${Gestos.tiempo(pos)} / ${Gestos.tiempo(e.duracionMs)}", estilo = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.weight(1f))
                val quedaMin = ((e.duracionMs - pos) / 60_000).toInt()
                if (e.duracionMs > 0) {
                    Texto(
                        Frases.formatos.terminaALas(TerminaALas.hora(TerminaALas.fin(quedaMin, LocalTime.now()))),
                        color = Colores.Texto2,
                        estilo = MaterialTheme.typography.labelLarge,
                    )
                }
                IconButton(onClick = onBloquear) { Icono(Iconos.Bloquear, Frases.reproductor.bloquear) }
            }
        }
    }
}

@Composable
private fun AvisoIdiomaReproductor(texto: String?, controles: Boolean, onCambiar: () -> Unit, onDescartar: () -> Unit, modifier: Modifier) {
    var reciente by remember(texto) { mutableStateOf(true) }
    LaunchedEffect(texto) {
        if (texto != null) {
            delay(AVISO_IDIOMA_MS)
            reciente = false
        }
    }
    AnimatedVisibility(
        visible = texto != null && (reciente || controles),
        enter = fadeIn(Movimiento.transicion()),
        exit = fadeOut(Movimiento.transicion()),
        modifier = modifier,
    ) {
        Column(
            Modifier.widthIn(max = 420.dp).translucido(RoundedCornerShape(Formas.Grande), conTexto = true).padding(16.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Texto(texto.orEmpty(), estilo = MaterialTheme.typography.bodyLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BotonPrincipal(Frases.ficha.cambiarEnlace, onCambiar, icono = Iconos.CambiarFuente)
                BotonSecundario(Frases.reproductor.seguirAsi, onDescartar)
            }
        }
    }
}

private const val AVISO_IDIOMA_MS = 12_000L

@Composable
private fun OfertaReproductor(oferta: Oferta, visible: Boolean, onPulsar: () -> Unit, onCancelar: () -> Unit, modifier: Modifier) {
    AnimatedVisibility(
        visible = visible && oferta != Oferta.Ninguna,
        enter = fadeIn(Movimiento.transicion()),
        exit = fadeOut(Movimiento.transicion()),
        modifier = modifier,
    ) {
        when (oferta) {
            is Oferta.Saltar -> BotonPrincipal(oferta.texto, onPulsar, sobreVideo = true)
            // Una sola pastilla: tocarla pasa ya. Con la cuenta en marcha, su línea y un aspa pequeña al lado que la cancela.
            is Oferta.Siguiente -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    BotonPrincipal(Frases.reproductor.siguienteEpisodio, onPulsar, icono = Iconos.Reproducir, sobreVideo = true)
                    oferta.restanteS?.let { LineaDelSiguiente(it, Modifier.matchParentSize()) }
                }
                if (oferta.restanteS != null) {
                    IconButton(
                        onClick = onCancelar,
                        modifier = Modifier.size(48.dp).background(Colores.SobreVideo, CircleShape).border(1.dp, Colores.Borde, CircleShape),
                    ) {
                        Icono(Iconos.Cerrar, Frases.navegacion.cancelar)
                    }
                }
            }
            // La pregunta va aparte, en el centro ([SiguesViendo]).
            is Oferta.SiguesViendo, Oferta.Ninguna -> Unit
        }
    }
}

/** «¿Sigues viendo?», con el vídeo en pausa detrás de un velo. [siguiente]: el episodio que empezaría. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SiguesViendo(siguiente: String?, restanteS: Int, onSeguir: () -> Unit, onSalir: () -> Unit) {
    Box(
        // El velo se queda los toques, para que no lleguen al vídeo ni al candado.
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.7f)).pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(WindowInsets.safeDrawing).padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 440.dp).background(Colores.SobreVideo, RoundedCornerShape(Formas.Grande))
                .border(1.dp, Colores.Borde, RoundedCornerShape(Formas.Grande)).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Texto(Frases.reproductor.siguesViendo, estilo = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            Texto(
                listOfNotNull(siguiente, Frases.reproductor.seDetieneEn(restanteS)).joinToString(" · "),
                color = Colores.Texto2,
                estilo = MaterialTheme.typography.bodyLarge,
            )
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BotonPrincipal(Frases.reproductor.seguirViendo, onSeguir, icono = Iconos.Reproducir)
                BotonSecundario(Frases.reproductor.salir, onSalir)
            }
        }
    }
}

/** La línea que se llena en los 10 s, dentro de la pastilla, abajo. Solo se escala: la pastilla no se vuelve a componer por ella. */
@Composable
internal fun LineaDelSiguiente(restanteS: Int, modifier: Modifier) {
    val avance = avanceDeLaCuenta(restanteS)
    Box(modifier.padding(horizontal = 24.dp, vertical = 5.dp), contentAlignment = Alignment.BottomStart) {
        Box(Modifier.fillMaxWidth().height(3.dp).background(Colores.Texto.copy(alpha = 0.25f), CircleShape))
        Box(
            Modifier.fillMaxWidth().height(3.dp)
                .graphicsLayer {
                    scaleX = avance.floatValue
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
                .background(Colores.Texto, CircleShape),
        )
    }
}

/** Hasta dónde llega la línea, de 0 a 1: va a la marca de cada segundo en ese segundo y, si la cuenta vuelve a empezar, sale de cero. */
@Composable
private fun avanceDeLaCuenta(restanteS: Int): FloatState {
    val avance = remember { mutableFloatStateOf(0f) }
    val objetivo = SiguienteSolo.avance(restanteS)
    LaunchedEffect(objetivo) {
        val desde = if (objetivo < avance.floatValue) 0f else avance.floatValue
        val inicio = withFrameNanos { it }
        do {
            val parte = withFrameNanos { ((it - inicio) / 1e9f).coerceIn(0f, 1f) }
            avance.floatValue = desde + (objetivo - desde) * parte
        } while (parte < 1f)
    }
    return avance
}

@Composable
private fun Espera(e: EstadoReproductor, buscando: Boolean, onSalir: () -> Unit) {
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        IconButton(onClick = onSalir, modifier = Modifier.padding(8.dp)) { Icono(Iconos.Atras, Frases.navegacion.volver) }
        Column(
            Modifier.align(Alignment.Center).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Texto(e.titulo, estilo = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, maxLines = 2)
            e.subtitulo?.let { Texto(it, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyLarge) }
            Spacer(Modifier.height(8.dp))
            CircularProgressIndicator(Modifier.size(36.dp), color = Colores.Texto)
            Texto(
                if (buscando) Frases.contenido(e.idiomas.contenido).buscandoElMejor else (e.fuente ?: Frases.reproductor.preparandoVideo),
                color = Colores.Texto2,
                estilo = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Fallo(
    e: EstadoReproductor,
    f: Fase.Fallo,
    onReintentar: () -> Unit,
    onCambiar: () -> Unit,
    onSalir: () -> Unit,
    onVose: (() -> Unit)? = null,
    onFuentes: () -> Unit = {},
) {
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        IconButton(onClick = onSalir, modifier = Modifier.padding(8.dp)) { Icono(Iconos.Atras, Frases.navegacion.volver) }
        Column(
            // En horizontal, el aviso largo sin castellano y sus botones no caben en el alto del móvil: se desplaza.
            Modifier.align(Alignment.Center).widthIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icono(Iconos.Error, null, tamano = 36.dp, color = Colores.Texto2)
            Texto(e.titulo + (e.subtitulo?.let { " · $it" } ?: ""), estilo = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, maxLines = 2)
            Texto(f.causa, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            // Sin castellano: la versión original en caché, con los subtítulos que tocan.
            onVose?.let {
                BotonPrincipal(Frases.contenido(e.idiomas.contenido).verEnVersionOriginal, it, pie = FrasesPistas.conSubtitulos(e.idiomas), icono = Iconos.Reproducir)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (f.cambiar) BotonPrincipal(Frases.ficha.cambiarEnlace, onCambiar, icono = Iconos.CambiarFuente)
                if (f.cambiar || onVose != null) BotonSecundario(Frases.cuentas.reintentar, onReintentar, icono = Iconos.Reintentar)
                else BotonPrincipal(Frases.cuentas.reintentar, onReintentar, icono = Iconos.Reintentar)
                // Puede faltar una fuente con castellano: a Ajustes › Fuentes, donde se añaden.
                if (f.irAFuentes) BotonSecundario(Frases.reproductor.irAFuentes, onFuentes, icono = Iconos.Fuentes)
            }
        }
    }
}
