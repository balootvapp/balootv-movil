package app.balootv.movil.ui.ficha

import app.balootv.movil.dominio.Sinopsis
import app.balootv.movil.ui.componentes.translucido
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.MaterialTheme
import app.balootv.movil.R
import app.balootv.movil.dominio.EpisodioTele
import app.balootv.movil.dominio.Ids
import app.balootv.movil.dominio.Plataformas
import app.balootv.movil.dominio.Saga
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.ui.AVISO_MS
import app.balootv.movil.ui.Ruta
import app.balootv.movil.ui.componentes.AvisoApuntada
import app.balootv.movil.ui.componentes.AvisoNoApuntada
import app.balootv.movil.ui.componentes.LocalVistos
import app.balootv.movil.ui.componentes.HojaIrAAjustes
import app.balootv.movil.ui.componentes.DialogoConfirmar
import app.balootv.movil.ui.componentes.Pregunta
import app.balootv.movil.ui.componentes.Barrita
import app.balootv.movil.reproductor.Reproducir
import app.balootv.movil.ui.componentes.rememberPuerta
import app.balootv.movil.ui.componentes.BotonDescarga
import app.balootv.movil.ui.componentes.BotonPrincipal
import app.balootv.movil.descargas.Descarga
import app.balootv.movil.ui.componentes.BotonSecundario
import app.balootv.movil.ui.tema.LetraCompartida
import app.balootv.movil.ui.componentes.Cartel
import app.balootv.movil.carteles.conTamanoDeCartel
import app.balootv.movil.carteles.paraCartel
import app.balootv.movil.ui.componentes.ConHojaAcciones
import app.balootv.movil.ui.componentes.Esqueleto
import app.balootv.movil.ui.componentes.Icono
import app.balootv.movil.ui.componentes.IconoConTexto
import app.balootv.movil.ui.componentes.Iconos
import app.balootv.movil.ui.componentes.PildoraNota
import app.balootv.movil.ui.componentes.Imagen
import app.balootv.movil.ui.componentes.Vacio
import app.balootv.movil.ui.componentes.Escena
import app.balootv.movil.ui.componentes.cristalBarra
import app.balootv.movil.ui.componentes.fuenteCristal
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.LocalDiseno
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.Movimiento
import app.balootv.movil.ui.tema.LocalEstiloDescripcion
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Texto
import app.balootv.movil.ui.lista.descripcionCartel
import kotlinx.coroutines.delay
import java.time.LocalTime

/**
 * La ficha de un título: el fondo a sangre con el velo de la tele, título, meta con la nota de TMDB, dónde
 * se ve en España, Reproducir, Visto o Vista y Apuntar o Apuntada, y la sinopsis. Al apuntar sale arriba el aviso «Apuntada en
 * Mi lista» durante 2,5 s. En una serie, al final, sus episodios
 * ([SeccionEpisodios]): el elegido es el que manda el botón.
 */
@Composable
fun PantallaFicha(
    onAtras: () -> Unit,
    onAjustes: () -> Unit,
    onFicha: (Ruta.Ficha) -> Unit,
    /** Los avisos de «Vincula Trakt o SIMKL»: a Ajustes › Cuenta. */
    onCuenta: () -> Unit = onAjustes,
    /** Una persona de «Dirección y reparto»: a su pantalla. */
    onPersona: (Ruta.Persona) -> Unit = {},
    viewModel: FichaViewModel = hiltViewModel(),
    episodiosViewModel: EpisodiosViewModel = hiltViewModel(),
    descargasViewModel: DescargasFichaViewModel = hiltViewModel(),
    fuentesViewModel: FuentesFichaViewModel = hiltViewModel(),
) {
    val descargas by descargasViewModel.descargas.collectAsStateWithLifecycle()
    val fuentes by fuentesViewModel.estado.collectAsStateWithLifecycle()
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val saga by viewModel.saga.collectAsStateWithLifecycle()
    val poscreditos by viewModel.poscreditos.collectAsStateWithLifecycle()
    val nota by viewModel.nota.collectAsStateWithLifecycle()
    val logo by viewModel.logo.collectAsStateWithLifecycle()
    val episodios by episodiosViewModel.estado.collectAsStateWithLifecycle()
    val apuntada by viewModel.apuntada.collectAsStateWithLifecycle()
    val noApuntada by viewModel.noApuntada.collectAsStateWithLifecycle()
    LaunchedEffect(apuntada, noApuntada) {
        if (apuntada || noApuntada) {
            delay(AVISO_MS)
            viewModel.olvidarApuntada()
        }
    }
    val contexto = LocalContext.current
    val puerta = rememberPuerta(onAjustes)
    ConHojaAcciones { abrir ->
        ContenidoFicha(
            estado, apuntada, onAtras, onCuenta,
            episodios = episodios,
            noApuntada = noApuntada,
            onTemporada = episodiosViewModel::elegirTemporada,
            onEpisodio = episodiosViewModel::elegir,
            onReintentarEpisodios = episodiosViewModel::reintentar,
            onReintentar = viewModel::reintentar,
            onVisto = viewModel::alternarVisto,
            onQuitar = viewModel::quitar,
            onApuntar = viewModel::apuntar,
            onMas = abrir,
            saga = saga,
            onFicha = onFicha,
            onPersona = onPersona,
            poscreditos = poscreditos,
            nota = nota,
            logo = logo,
            onReproducir = { titulo, episodio ->
                puerta.comprobar { Reproducir.peticion(titulo, episodio)?.let { Reproducir.abrir(contexto, it) } }
            },
            onCambiarFuente = { titulo, episodio ->
                puerta.comprobar { Reproducir.peticion(titulo, episodio)?.let(fuentesViewModel::abrir) }
            },
            descargas = descargas,
            onDescargar = { t, e -> puerta.comprobar { descargasViewModel.descargar(t, e) } },
            onDescargarTemporada = { t, l -> puerta.comprobar { descargasViewModel.descargarTemporada(t, l) } },
            onVerDescarga = { d -> Reproducir.abrir(contexto, d.peticion) },
        )
    }
    HojaFuentesFicha(fuentes, fuentesViewModel.servicio(), fuentesViewModel.variosServicios(), onCerrar = fuentesViewModel::cerrar) { p ->
        fuentesViewModel.cerrar()
        Reproducir.abrir(contexto, p)
    }
}

@Composable
private fun ContenidoFicha(
    estado: EstadoFicha,
    apuntada: Boolean,
    onAtras: () -> Unit,
    onAjustes: () -> Unit,
    onReintentar: () -> Unit,
    onVisto: (vista: Boolean) -> Unit,
    onQuitar: () -> Unit,
    onApuntar: () -> Unit,
    onMas: (Titulo) -> Unit,
    episodios: EstadoEpisodios = EstadoEpisodios(CargaEpisodios.NADA),
    onTemporada: (Int) -> Unit = {},
    onEpisodio: (EpisodioTele) -> Unit = {},
    onReintentarEpisodios: () -> Unit = {},
    saga: Saga? = null,
    onFicha: (Ruta.Ficha) -> Unit = {},
    onPersona: (Ruta.Persona) -> Unit = {},
    poscreditos: String? = null,
    nota: Float? = null,
    logo: LogoFicha = LogoFicha.Texto,
    onReproducir: (Titulo, EpisodioTele?) -> Unit = { _, _ -> },
    onCambiarFuente: (Titulo, EpisodioTele?) -> Unit = { _, _ -> },
    descargas: Map<String, Descarga> = emptyMap(),
    onDescargar: (Titulo, EpisodioTele?) -> Unit = { _, _ -> },
    onDescargarTemporada: (Titulo, List<EpisodioTele>) -> Unit = { _, _ -> },
    onVerDescarga: (Descarga) -> Unit = {},
    noApuntada: Boolean = false,
) {
    val desplazamiento = rememberScrollState()
    // La hora del aparato (la misma que usa el reproductor, no la de Madrid: en Canarias o fuera daba otra), que cambia
    // al cambiar el minuto: «termina a las» no se queda atrás con la ficha abierta.
    val ahora by produceState(LocalTime.now()) {
        while (true) {
            val ya = LocalTime.now()
            value = ya
            delay(60_000L - ya.second * 1_000L - ya.nano / 1_000_000)
        }
    }

    Escena((estado as? EstadoFicha.Datos)?.titulo?.let { it.fondo ?: it.cartel }) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val ancho = maxWidth
        // El fondo y el arranque del texto van con el alto, salvo en la tablet en vertical: ahí, con el ancho.
        val alto = altoDeEscena(maxHeight.value, ancho.value).dp
        when (estado) {
            EstadoFicha.Cargando -> Esqueletos(alto)
            is EstadoFicha.Error -> Vacio(estado.mensaje, "Reintentar", onReintentar)
            is EstadoFicha.Datos -> Column(Modifier.fillMaxSize().fuenteCristal().verticalScroll(desplazamiento)) {
                Box {
                    Fondo(estado.titulo.fondo, alto)
                    Column(
                        Modifier.padding(top = alto * ARRANQUE).padding(horizontal = Lado).navigationBarsPadding()
                            .padding(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val dosColumnas = LocalDiseno.current.fichaDosColumnas
                        val anchoColumna = if (dosColumnas) (ancho - Lado * 2 - 32.dp) / 2 else ancho - Lado * 2
                        // Lo que el logotipo puede subir sobre la imagen sin llegar a «Atrás» y «⋯».
                        val altoLibre = alto * ARRANQUE - ALTO_BARRA - WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                        val datos: @Composable () -> Unit = {
                            Datos(
                                estado, onAjustes, onVisto, onQuitar, onApuntar,
                                nombre = { TituloDeFicha(estado.titulo.titulo, logo, anchoColumna, altoLibre, tableta = ancho >= ANCHO_TABLETA.dp) },
                                termina = lineaTermina(estado.titulo, estado.enCurso, episodios.elegido, episodios.enCurso, ahora, episodios.duracionEnCurso),
                                poscreditos = poscreditos,
                                nota = nota,
                                reproducir = episodioQueToca(estado.titulo, episodios),
                                sinEpisodios = episodios.carga == CargaEpisodios.ERROR,
                                onReproducir = { onReproducir(estado.titulo, episodioQueToca(estado.titulo, episodios)) },
                                onCambiarFuente = { onCambiarFuente(estado.titulo, episodioQueToca(estado.titulo, episodios)) },
                                descarga = Reproducir.peticion(estado.titulo)?.let { descargas[it.clave] },
                                onDescargar = { onDescargar(estado.titulo, null) },
                                onVerDescarga = onVerDescarga,
                            )
                        }
                        val resto: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { anchoResto ->
                            SeccionEpisodios(
                                episodios, onTemporada, onEpisodio, onReintentarEpisodios,
                                onReproducir = { e -> onReproducir(estado.titulo, e) },
                                descargaDe = { e -> Reproducir.peticion(estado.titulo, e)?.let { descargas[it.clave] } },
                                onDescargar = { e -> onDescargar(estado.titulo, e) },
                                onVerDescarga = onVerDescarga,
                                onDescargarTemporada = { l -> onDescargarTemporada(estado.titulo, l) },
                            )
                            saga?.let { FilaSaga(it, estado.titulo.clave, anchoResto, onFicha) }
                            // Lo último de la ficha; sin nadie que enseñar, sin fila.
                            estado.titulo.reparto?.takeIf { it.isNotEmpty() }?.let { FilaReparto(it, anchoResto, onPersona) }
                        }
                        // En la tablet, dos columnas: la ficha y sus botones a un lado; episodios, saga y reparto al otro.
                        if (dosColumnas) {
                            Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) { datos() }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) { resto((ancho - Lado * 2 - 32.dp) / 2) }
                            }
                        } else {
                            datos()
                            resto(ancho)
                        }
                    }
                }
            }
        }
        // Cuando el texto llega a la altura de «Atrás» y «⋯», una franja del fondo detrás de ellos para que no se monten.
        val densidad = LocalDensity.current
        val umbral = with(densidad) { (alto * ARRANQUE - ALTO_BARRA).roundToPx() } - WindowInsets.statusBars.getTop(densidad)
        AnimatedVisibility(
            visible = estado is EstadoFicha.Datos && desplazamiento.value > umbral,
            enter = fadeIn(Movimiento.transicion()),
            exit = fadeOut(Movimiento.transicion()),
        ) {
            // La barra fija, en cristal: desenfoca la ficha que pasa por debajo.
            Box(Modifier.fillMaxWidth().cristalBarra().statusBarsPadding().height(ALTO_BARRA))
        }
        Atras(onAtras)
        // «⋯» abre la hoja de la pulsación larga; sin Trakt no hay nada que hacer en ella.
        (estado as? EstadoFicha.Datos)?.takeIf { it.aviso == null }?.let { datos ->
            Mas(Modifier.align(Alignment.TopEnd)) { onMas(datos.titulo) }
        }
        AnimatedVisibility(
            visible = apuntada,
            // Arriba, bajo «Atrás» y sobre el fondo: abajo taparía la sinopsis, que es lo último de la ficha.
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 64.dp),
            enter = fadeIn(Movimiento.transicion()),
            exit = fadeOut(Movimiento.transicion()),
        ) {
            AvisoApuntada((estado as? EstadoFicha.Datos)?.titulo?.titulo.orEmpty())
        }
        // Lo que la cuenta no deja apuntar (con SIMKL, lo ya visto): se dice en el mismo sitio, y el botón no cambia.
        AnimatedVisibility(
            visible = noApuntada,
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 64.dp),
            enter = fadeIn(Movimiento.transicion()),
            exit = fadeOut(Movimiento.transicion()),
        ) {
            AvisoNoApuntada()
        }
    }
    }
}

/**
 * El fondo de TMDB a sangre bajo la barra de estado y el velo de la tele: transparente hasta el 30 % y `Fondo` al
 * 72 %, pasando por el 85 % donde empieza el texto, para que se lea sobre un fondo con mucho detalle.
 */
@Composable
private fun Fondo(url: String?, alto: Dp) {
    val altoFondo = alto * FIN_VELO
    Box(Modifier.fillMaxWidth().height(altoFondo)) {
        if (url != null) {
            // La imagen se funde hacia abajo con la escena (la misma carátula, desenfocada) en vez de con un gris.
            Imagen(
                url, null,
                Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
                    drawContent()
                    drawRect(
                        Brush.verticalGradient(0f to Color.Black, INICIO_VELO / FIN_VELO to Color.Black, 1f to Color.Transparent),
                        blendMode = BlendMode.DstIn,
                    )
                },
                conFondo = false,
            )
        } else {
            // Sin fondo en TMDB, Baloo en su sitio, como en los vacíos.
            Image(
                painterResource(R.drawable.balootv_banner), contentDescription = null,
                modifier = Modifier.align(Alignment.Center).width(160.dp).clip(RoundedCornerShape(Formas.Tarjeta)),
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    // El velo va referido a la pantalla entera; el fondo acaba donde el velo ya es opaco.
                    0f to Color.Transparent,
                    INICIO_VELO / FIN_VELO to Color.Transparent,
                    ARRANQUE / FIN_VELO to Colores.Fondo.copy(alpha = 0.55f),
                    1f to Color.Transparent,
                ),
            ),
        )
    }
}

/** Los botones redondos de la ficha: un `IconButton` de M3 sobre un fondo translúcido, para que se vean sobre la imagen. */
@Composable
private fun BotonSobreImagen(icono: Int, descripcion: String, modifier: Modifier, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = modifier.size(48.dp),
        colors = IconButtonDefaults.iconButtonColors(containerColor = Colores.Superficie.copy(alpha = 0.72f)),
    ) {
        Icono(icono, descripcion, tamano = 22.dp, color = LocalContentColor.current)
    }
}

@Composable
private fun Atras(onAtras: () -> Unit) {
    BotonSobreImagen(Iconos.Atras, "Volver", Modifier.statusBarsPadding().padding(start = 12.dp, top = 8.dp), onAtras)
}

@Composable
private fun Mas(modifier: Modifier, onClick: () -> Unit) {
    BotonSobreImagen(Iconos.Mas, "Más acciones", modifier.statusBarsPadding().padding(end = 12.dp, top = 8.dp), onClick)
}

/**
 * Visto y Apuntar, de ida y vuelta: sin hacer, de contorno y translúcidos, como una acción por hacer; hechos, «Vista» y
 * «Apuntada» encendidos ([BotonSecundario] activo, icono relleno), y otra pulsación lo deshace (por si se pulsó sin
 * querer). En una serie, Visto toca todos sus episodios: pregunta antes ([preguntaBotonVisto]). Sin [habilitado] (sin
 * cuenta) se ven apagados y al tocarlos llaman a [onSinCuenta], que explica qué hace falta.
 */
@Composable
internal fun RowScope.BotonesVistoYLista(
    tipo: Tipo,
    vista: Boolean,
    apuntada: Boolean,
    habilitado: Boolean,
    onVisto: (vista: Boolean) -> Unit,
    onQuitar: () -> Unit,
    onApuntar: () -> Unit,
    onSinCuenta: () -> Unit = {},
) {
    var preguntando by remember { mutableStateOf<Pregunta?>(null) }
    // Junto al botón de descargar y con el texto en Muy grande, «Apuntar» encoge: «Visto», con él.
    val letra = remember { LetraCompartida() }
    BotonSecundario(
        textoBotonVisto(vista),
        if (!habilitado) onSinCuenta else { { preguntaBotonVisto(tipo, vista)?.let { preguntando = it } ?: onVisto(vista) } },
        Modifier.weight(1f), apagado = !habilitado,
        icono = if (vista) Iconos.VistoRelleno else Iconos.Visto, activo = vista, letra = letra,
    )
    preguntando?.let { pregunta ->
        DialogoConfirmar(pregunta, onSi = { preguntando = null; onVisto(vista) }, onNo = { preguntando = null })
    }
    BotonSecundario(
        textoBotonApuntar(apuntada), if (!habilitado) onSinCuenta else if (apuntada) onQuitar else onApuntar, Modifier.weight(1f), apagado = !habilitado,
        icono = if (apuntada) Iconos.MiListaRelleno else Iconos.Apuntar, activo = apuntada, letra = letra,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Datos(
    estado: EstadoFicha.Datos,
    onAjustes: () -> Unit,
    onVisto: (vista: Boolean) -> Unit,
    onQuitar: () -> Unit,
    onApuntar: () -> Unit,
    nombre: @Composable () -> Unit,
    termina: Termina?,
    poscreditos: String?,
    nota: Float?,
    reproducir: EpisodioTele? = null,
    sinEpisodios: Boolean = false,
    onReproducir: () -> Unit = {},
    onCambiarFuente: () -> Unit = {},
    descarga: Descarga? = null,
    onDescargar: () -> Unit = {},
    onVerDescarga: (Descarga) -> Unit = {},
) {
    val titulo = estado.titulo
    nombre()
    // La nota en su píldora, como en la tele; el año, los géneros, las temporadas y, en las películas con escena en los
    // créditos (C6), el reloj de arena, que dice cuál al mantenerlo pulsado.
    val meta = metaFicha(titulo)
    val textoNota = notaImdb(nota)
    if (textoNota != null || meta.isNotEmpty() || poscreditos != null) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val centro = Modifier.align(Alignment.CenterVertically)
            textoNota?.let { PildoraNota(it, centro) }
            if (meta.isNotEmpty()) Texto(meta + if (poscreditos != null) " ·" else "", color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, modifier = centro)
            poscreditos?.let { IconoConTexto(Iconos.Escena, it, centro) }
        }
    }
    termina?.let { LineaTermina(it) }
    // Solo los logos: la frase entera la lee TalkBack.
    disponibleEn(titulo.plataformas)?.let { texto ->
        Row(Modifier.clearAndSetSemantics { contentDescription = texto }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            titulo.plataformas.forEach { plataforma ->
                Imagen(plataforma.logoUrl, null, Modifier.size(26.dp).clip(RoundedCornerShape(Formas.Marca)))
            }
        }
    }
    val puede = Reproducir.peticion(titulo, reproducir) != null
    BotonPrincipal(
        "Reproducir", onClick = onReproducir, habilitado = puede,
        pie = textoBotonReproducir(titulo, reproducir, puede, sinEpisodios),
        pieCargando = cargandoEpisodioReproducir(titulo, reproducir, sinEpisodios),
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp), icono = Iconos.Reproducir,
    )
    // Lo secundario (como la tele y Windows): ver los enlaces antes de empezar y arrancar con el elegido.
    if (puede) BotonSecundario("Cambiar enlace", onCambiarFuente, Modifier.fillMaxWidth(), icono = Iconos.CambiarFuente)
    val conTrakt = estado.aviso == null
    // Sin cuenta, la explicación de abajo puede quedar fuera de la vista (la tablet en horizontal): al tocar, se dice.
    var sinCuenta by remember { mutableStateOf(false) }
    estado.aviso?.let { aviso ->
        val (tituloAviso, textoAviso) = avisoSinCuenta(aviso)
        HojaIrAAjustes(sinCuenta, tituloAviso, textoAviso, onAjustes = { sinCuenta = false; onAjustes() }, onCerrar = { sinCuenta = false })
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        BotonesVistoYLista(
            titulo.tipo, estaVisto(titulo, LocalVistos.current), estado.enPendientes, conTrakt, onVisto, onQuitar, onApuntar,
            onSinCuenta = { sinCuenta = true },
        )
        // La película se descarga desde aquí; los episodios, cada uno en su fila.
        if (titulo.tipo != Tipo.SERIE && puede) {
            BotonDescarga(descarga, "la película", onDescargar, { descarga?.let(onVerDescarga) }, tamano = 48.dp)
        }
    }
    when (estado.aviso) {
        AvisoTrakt.SIN_VINCULAR -> AvisoTocable("Vincula Trakt o SIMKL en Ajustes para apuntarla o marcarla vista.", onAjustes)
        AvisoTrakt.CADUCADA -> AvisoTocable("Se ha cerrado la sesión de tu cuenta. Vuelve a vincular en Ajustes.", onAjustes)
        null -> Unit
    }
    // Sin sinopsis en castellano, el hueco se cierra.
    // Sin la publicidad que traen algunas fichas de TMDB; si no queda nada, tampoco hay hueco.
    Sinopsis.limpia(titulo.sinopsis)?.let {
        Texto(it, color = Colores.Texto2, estilo = LocalEstiloDescripcion.current, modifier = Modifier.padding(top = 4.dp))
    }
}

/** «2 h 25 min · 🏁 18:47», o con la barrita delante si está a medias; TalkBack lee la frase de C4. */
@Composable
private fun LineaTermina(termina: Termina) {
    Row(
        Modifier.clearAndSetSemantics { contentDescription = termina.descripcion },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        termina.progreso?.let { Barrita(it) }
        Texto(termina.medida + if (termina.hora != null) " ·" else "", color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
        termina.hora?.let {
            Icono(Iconos.Termina, null, color = Colores.Texto2, tamano = 16.dp)
            Texto(it, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
        }
    }
}

/**
 * Las películas de la saga ya estrenadas, en orden (C5), con el año y el ✓ de vista. La abierta va en su sitio y no se
 * toca. La fila va de borde a borde ([ancho] de la pantalla) aunque la ficha lleve margen.
 */
@Composable
private fun FilaSaga(saga: Saga, abierta: String, ancho: Dp, onFicha: (Ruta.Ficha) -> Unit) {
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // «Saga», como en la tele: «Marea - Colección» repite lo que ya dicen los carteles; TalkBack lee el nombre.
        Texto(
            "Saga", estilo = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading(); contentDescription = saga.nombre },
        )
        LazyRow(
            Modifier.requiredWidth(ancho),
            contentPadding = PaddingValues(horizontal = Lado),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(saga.partes, key = { it.titulo.clave }) { parte ->
                val titulo = parte.titulo
                val tmdbId = titulo.ids.tmdb
                Cartel(
                    url = titulo.cartel,
                    titulo = titulo.titulo,
                    logoPlataforma = null,
                    pie = pieSaga(parte),
                    ancho = AnchoCartelSaga.conTamanoDeCartel(),
                    onClick = if (titulo.clave != abierta && tmdbId != null) ({ onFicha(Ruta.Ficha(titulo.tipo.tmdb, tmdbId)) }) else null,
                    descripcion = descripcionCartel(titulo, null),
                    vista = parte.vista || titulo.clave in LocalVistos.current,
                    para = remember(titulo) { titulo.paraCartel() },
                )
            }
        }
    }
}

@Composable
private fun AvisoTocable(texto: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Formas.Pequeno))
            .translucido(RoundedCornerShape(Formas.Pequeno), conTexto = true)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Texto(texto, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Texto("Ajustes", color = Colores.Texto, estilo = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

/** Lo mismo que la ficha con datos, en huecos: el fondo, el título, la meta, los botones y la sinopsis. */
@Composable
private fun Esqueletos(alto: Dp) {
    val chip = RoundedCornerShape(Formas.Marca)
    Box(Modifier.fillMaxSize()) {
        Esqueleto(RoundedCornerShape(0.dp), Modifier.fillMaxWidth().height(alto * ARRANQUE - 16.dp))
        Column(
            Modifier.padding(top = alto * ARRANQUE).padding(horizontal = Lado),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Esqueleto(chip, Modifier.fillMaxWidth(0.6f).height(34.dp))
            Esqueleto(chip, Modifier.fillMaxWidth(0.75f).height(16.dp))
            Esqueleto(chip, Modifier.fillMaxWidth(0.55f).height(22.dp))
            Esqueleto(RoundedCornerShape(Formas.Grande), Modifier.fillMaxWidth().height(64.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Esqueleto(RoundedCornerShape(Formas.Grande), Modifier.weight(1f).height(48.dp))
                Esqueleto(RoundedCornerShape(Formas.Grande), Modifier.weight(1f).height(48.dp))
            }
            repeat(3) { Esqueleto(chip, Modifier.fillMaxWidth().height(18.dp)) }
        }
    }
}

private val Lado = 18.dp

/** Como los carteles de Ideas. */
private val AnchoCartelSaga = 96.dp

/**
 * El alto con el que se calculan el fondo y dónde empieza el texto. En vertical con ancho de tablet (600 dp o más) la
 * pantalla es tan alta que el título quedaría a media pantalla con el fondo estirado: se acota a [ALTO_POR_ANCHO] veces
 * el ancho. En el móvil y en horizontal, el alto tal cual. En dp.
 */
internal fun altoDeEscena(alto: Float, ancho: Float): Float =
    if (ancho >= ANCHO_TABLETA && alto > ancho) minOf(alto, ancho * ALTO_POR_ANCHO) else alto

private const val ANCHO_TABLETA = 600f
private const val ALTO_POR_ANCHO = 1.0f

/** Lo que ocupan «Atrás» y «⋯» bajo la barra de estado: 8 dp de margen, 48 de toque y 8 de aire. */
private val ALTO_BARRA = 64.dp

/** El velo de la ficha, en fracciones del alto de la pantalla, y dónde empieza el texto. */
private const val INICIO_VELO = 0.30f
private const val FIN_VELO = 0.72f
private const val ARRANQUE = 0.54f

private val PENSION_EJEMPLO = Titulo(
    Tipo.SERIE, Ids(11), "Pensión Albatros", anio = 2025, episodios = 4, temporadas = 1, notaTmdb = 8.2f,
    generos = listOf("Drama", "Crimen"),
    sinopsis = "Una familia reabre la vieja pensión del puerto y descubre que sus huéspedes guardan más de un secreto. " +
        "Cuatro episodios.",
    plataformas = listOf(Plataformas.porId(8)!!),
)

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, heightDp = 780)
@Composable
private fun VistaFicha() = TemaBalooTV {
    ContenidoFicha(
        EstadoFicha.Datos(PENSION_EJEMPLO, null, enPendientes = true),
        false, {}, {}, {}, {}, {}, {}, {},
    )
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, heightDp = 780)
@Composable
private fun VistaFichaCargando() = TemaBalooTV {
    ContenidoFicha(EstadoFicha.Cargando, false, {}, {}, {}, {}, {}, {}, {})
}
