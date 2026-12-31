package app.balootv.movil.ui.inicio

import androidx.compose.foundation.combinedClickable
import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.ui.componentes.LocalEnTuLista
import app.balootv.movil.ui.componentes.LocalVistos
import androidx.compose.ui.platform.LocalContext
import app.balootv.movil.ui.LocalHuecoInferior
import app.balootv.movil.actualizador.AvisoActualizacion
import app.balootv.movil.ui.componentes.rememberPuerta
import app.balootv.movil.ui.componentes.DeEsaVez
import app.balootv.movil.reproductor.Reproducir
import app.balootv.movil.reproductor.PeticionReproduccion
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.balootv.movil.ui.tema.Ancho
import app.balootv.movil.ui.tema.LocalDiseno
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.balootv.movil.dominio.ClaseFila
import app.balootv.movil.dominio.EnCurso
import app.balootv.movil.dominio.FilaIdeas
import app.balootv.movil.dominio.Episodio
import app.balootv.movil.dominio.EpisodioSemana
import app.balootv.movil.dominio.Estreno
import app.balootv.movil.dominio.Ids
import app.balootv.movil.dominio.Inicio
import app.balootv.movil.dominio.Plataformas
import app.balootv.movil.dominio.EpisodioTele
import app.balootv.movil.dominio.SeguirViendo
import app.balootv.movil.dominio.TarjetaSeguir
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.dominio.Visto
import app.balootv.movil.ui.Ruta
import app.balootv.movil.ui.componentes.Cartel
import app.balootv.movil.carteles.conTamanoDeCartel
import app.balootv.movil.carteles.paraCartel
import app.balootv.movil.carteles.anchoSeguirViendo
import app.balootv.movil.ui.componentes.plataformaDelCartel
import app.balootv.movil.ui.componentes.urlLogo
import app.balootv.movil.ui.componentes.Esqueleto
import app.balootv.movil.ui.componentes.ArribaSiEntraUnAviso
import app.balootv.movil.ui.componentes.Icono
import app.balootv.movil.ui.componentes.Iconos
import app.balootv.movil.ui.componentes.Imagen
import app.balootv.movil.ui.componentes.PantallaConMarco
import app.balootv.movil.ui.componentes.translucido
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.TextButton
import app.balootv.movil.ui.componentes.ConHojaAcciones
import app.balootv.movil.ui.componentes.TarjetaEnCurso
import app.balootv.movil.ui.ficha.FuentesFicha
import app.balootv.movil.ui.ficha.FuentesFichaViewModel
import app.balootv.movil.ui.ficha.HojaFuentesFicha
import app.balootv.movil.ui.componentes.Vacio
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Texto
import app.balootv.movil.ui.lista.descripcionCartel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Margen de los lados en el móvil (Cristal §5). */
private val Lado = 16.dp

private val AnchoUltimo = 66.dp
private val AnchoMiniatura = 52.dp

/**
 * Inicio, como el de la tele y Windows: Seguir viendo en 16:9 y debajo las filas de recomendaciones del día (temporada
 * nueva, Para ti, Porque viste…, lo de la semana y lo del mes); después, los episodios de esta semana, los próximos
 * estrenos y lo último que has visto, todo de Room. Tirar hacia abajo pide a Trakt. [onFicha] abre la ficha de un título con id de TMDB; los que no lo tienen no reaccionan. La
 * pulsación larga en Seguir viendo y en Lo último abre la hoja de acciones; [onHoja] dice si está abierta.
 */
@Composable
fun PantallaInicio(
    onAjustes: () -> Unit,
    onVincular: () -> Unit,
    onFicha: (Ruta.Ficha) -> Unit,
    onHoja: (Boolean) -> Unit,
    onHistorial: () -> Unit,
    viewModel: InicioViewModel = hiltViewModel(),
    ideas: IdeasViewModel = hiltViewModel(),
    temporada: TemporadaViewModel = hiltViewModel(),
    fuentesViewModel: FuentesFichaViewModel = hiltViewModel(),
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val deTemporada by temporada.fila.collectAsStateWithLifecycle()
    val filasIdeas by ideas.estado.collectAsStateWithLifecycle()
    val temporadasEnLaTele by ideas.temporadasEnLaTele.collectAsStateWithLifecycle()
    val refrescando by viewModel.refrescando.collectAsStateWithLifecycle()
    val enLaTele by viewModel.enLaTele.collectAsStateWithLifecycle()
    val seguir by viewModel.seguir.collectAsStateWithLifecycle()
    val proximos by viewModel.proximos.collectAsStateWithLifecycle()
    val semanaDeTmdb by viewModel.semanaDeTmdb.collectAsStateWithLifecycle()
    // Al volver a la pestaña o a la app, Seguir viendo con lo último de la tele.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.alEntrar() }
    val contexto = LocalContext.current
    val puerta = rememberPuerta(onAjustes, onHoja)
    val fuentes by fuentesViewModel.estado.collectAsStateWithLifecycle()
    // Con «Preguntar siempre», la lista de enlaces sale aquí mismo y al cerrarla se sigue en Inicio.
    LaunchedEffect(fuentes != FuentesFicha.Cerrado) { onHoja(fuentes != FuentesFicha.Cerrado) }
    // Tocar una tarjeta de Seguir viendo la reproduce; la ficha queda en la hoja de la pulsación larga.
    Box(Modifier.fillMaxSize()) {
    ConHojaAcciones(onHoja, primera = { t -> t.ficha()?.let { f -> DeEsaVez(Frases.navegacion.abrirLaFicha) { onFicha(f) } } }) { abrir, abrirEstreno ->
        ContenidoInicio(
            estado, refrescando, onAjustes, onVincular, onFicha, { abrir(it, null) }, abrirEstreno,
            onRefrescar = { viewModel.refrescar(); ideas.refrescar() },
            seguir, enLaTele, proximos, onHistorial,
            semanaDeTmdb = semanaDeTmdb,
            ideas = filasIdeas, temporadasEnLaTele = temporadasEnLaTele, deTemporada = deTemporada,
            // La hoja marca el episodio que anuncia la tarjeta.
            onMasSeguir = { tarjeta -> abrir(tarjeta.titulo, (tarjeta as? TarjetaSeguir.Siguiente)?.episodio) },
            onReproducir = { tarjeta ->
                val p = peticionDe(tarjeta, enLaTele)
                if (p != null) puerta.comprobar { fuentesViewModel.reproducir(p) { Reproducir.abrir(contexto, it) } } else tarjeta.titulo.ficha()?.let(onFicha)
            },
        )
    }
        // La versión nueva, abajo y por encima de la barra de navegación (o de la de gestos, en la tablet).
        val sistema = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        AvisoActualizacion(
            Modifier.align(Alignment.BottomCenter).padding(horizontal = Lado)
                .padding(bottom = maxOf(LocalHuecoInferior.current, sistema) + 12.dp),
        )
    }
    HojaFuentesFicha(fuentes, fuentesViewModel.servicio(), fuentesViewModel.variosServicios(), fuentesViewModel.titulo, onCerrar = fuentesViewModel::cerrar) { p ->
        fuentesViewModel.cerrar()
        Reproducir.abrir(contexto, p)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContenidoInicio(
    estado: EstadoInicio,
    refrescando: Boolean,
    onAjustes: () -> Unit,
    onVincular: () -> Unit,
    onFicha: (Ruta.Ficha) -> Unit,
    onMas: (Titulo) -> Unit,
    onMasEstreno: (Titulo) -> Unit,
    onRefrescar: () -> Unit,
    seguir: List<TarjetaSeguir> = emptyList(),
    enLaTele: Map<String, Episodio> = emptyMap(),
    proximos: List<Estreno> = emptyList(),
    onHistorial: () -> Unit = {},
    onReproducir: (TarjetaSeguir) -> Unit = {},
    onMasSeguir: (TarjetaSeguir) -> Unit = {},
    ideas: EstadoIdeas = EstadoIdeas.Vacio,
    temporadasEnLaTele: Map<String, Int> = emptyMap(),
    semanaDeTmdb: List<EpisodioSemana> = emptyList(),
    deTemporada: FilaIdeas? = null,
) {
    val primera = seguir.firstOrNull()?.titulo
    PantallaConMarco(
        titulo = Frases.navegacion.inicio,
        imagen = primera?.let { it.fondo ?: it.cartel },
        grande = true,
        acciones = { IconButton(onClick = onAjustes) { Icono(Iconos.Ajustes, Frases.navegacion.ajustes, color = LocalContentColor.current) } },
    ) { margen ->
        when (estado) {
            EstadoInicio.SinTrakt ->
                VacioDesplazable(margen, Frases.inicio.vinculaEnAjustes, Frases.navegacion.irAAjustes, onVincular)
            EstadoInicio.SesionCaducada ->
                VacioDesplazable(margen, Frases.cuentas.sesionDeTuCuentaCerrada, Frases.ajustes.vincular, onVincular)
            else -> {
                val tirar = rememberPullToRefreshState()
                PullToRefreshBox(
                    isRefreshing = refrescando && estado !is EstadoInicio.Cargando,
                    onRefresh = onRefrescar,
                    state = tirar,
                    modifier = Modifier.fillMaxSize(),
                    indicator = {
                        PullToRefreshDefaults.Indicator(
                            state = tirar,
                            isRefreshing = refrescando && estado !is EstadoInicio.Cargando,
                            modifier = Modifier.align(Alignment.TopCenter).padding(top = margen.calculateTopPadding()),
                        )
                    },
                ) {
                    when (estado) {
                        EstadoInicio.Cargando -> Esqueletos(margen)
                        // Sin nada a medias, las recomendaciones siguen siendo el Inicio.
                        is EstadoInicio.Vacio -> if (ideas is EstadoIdeas.Datos) {
                            Filas(margen, null, null, seguir, enLaTele, proximos, ideas, temporadasEnLaTele, onFicha, onMas, onMasEstreno, onHistorial, onReproducir, onMasSeguir, onRefrescar, semanaDeTmdb, deTemporada)
                        } else {
                            // Sin recomendaciones porque falló algo (la red, casi siempre): se dice, con «Reintentar».
                            val (texto, reintentar) = vacioInicio(ideas)
                            if (reintentar) VacioDesplazable(margen, texto, Frases.cuentas.reintentar, onRefrescar) else VacioDesplazable(margen, texto)
                        }
                        is EstadoInicio.Error -> VacioDesplazable(margen, estado.mensaje, Frases.cuentas.reintentar, onRefrescar)
                        is EstadoInicio.Datos -> Filas(
                            margen, estado.inicio, estado.aviso?.texto, seguir, enLaTele, proximos, ideas, temporadasEnLaTele,
                            onFicha, onMas, onMasEstreno, onHistorial, onReproducir, onMasSeguir, onRefrescar, semanaDeTmdb, deTemporada,
                        )
                        else -> Unit
                    }
                }
            }
        }
    }
}

/** El vacío de Baloo dentro de algo que se desplaza: con la letra al 200 % no se corta, y se puede tirar hacia abajo. */
@Composable
private fun VacioDesplazable(margen: PaddingValues, texto: String, accion: String? = null, onAccion: (() -> Unit)? = null) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val alto = maxHeight
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().heightIn(min = alto).padding(margen), contentAlignment = Alignment.Center) {
                Vacio(texto, accion, onAccion)
            }
        }
    }
}

private fun Titulo.ficha(): Ruta.Ficha? = ids.tmdb?.let { Ruta.Ficha(tipo.tmdb, it) }

@Composable
private fun Filas(
    margen: PaddingValues,
    inicio: Inicio?,
    aviso: String?,
    seguir: List<TarjetaSeguir>,
    enLaTele: Map<String, Episodio>,
    proximos: List<Estreno>,
    ideas: EstadoIdeas,
    temporadasEnLaTele: Map<String, Int>,
    onFicha: (Ruta.Ficha) -> Unit,
    onMas: (Titulo) -> Unit,
    onMasEstreno: (Titulo) -> Unit,
    onHistorial: () -> Unit,
    onReproducir: (TarjetaSeguir) -> Unit,
    onMasSeguir: (TarjetaSeguir) -> Unit,
    onRefrescar: () -> Unit,
    semanaDeTmdb: List<EpisodioSemana> = emptyList(),
    deTemporada: FilaIdeas? = null,
) {
    val anchoIdea = anchoCartelIdea()
    // El calendario de Trakt manda; sin él (SIMKL), el próximo episodio de TMDB de las series que se siguen.
    val semana = inicio?.semana.orEmpty().ifEmpty { semanaDeTmdb }
    val sinConexion = bandaSinConexion(inicio, ideas, Instant.now())
    val columna = rememberLazyListState()
    // Un aviso entra el primero, por delante de lo que ya se veía: la lista se quedaba anclada en «Seguir viendo» y el
    // aviso, escondido debajo de la cabecera. Si se estaba arriba, se vuelve al principio para que se vea.
    ArribaSiEntraUnAviso(columna, listOfNotNull(sinConexion, aviso).size)
    LazyColumn(
        Modifier.fillMaxSize(),
        state = columna,
        contentPadding = PaddingValues(top = margen.calculateTopPadding() + 8.dp, bottom = margen.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        sinConexion?.let { texto ->
            item(key = "sinconexion") { Banda(texto, onReintentar = onRefrescar) }
        }
        if (aviso != null) {
            item(key = "aviso") { Banda(aviso) }
        }
        if (seguir.isNotEmpty()) {
            item(key = "encurso") {
                // Los siguientes llegan de uno en uno; la fila se quedaría en la tarjeta que ya estaba y escondería a
                // la izquierda la nueva, que es la más reciente. Si llega una delante, se vuelve al principio.
                val fila = rememberLazyListState()
                val primera = seguir.first().titulo.clave
                LaunchedEffect(primera) { if (!fila.isScrollInProgress) fila.scrollToItem(0) }
                val anchoSeguir = anchoSeguirViendo(Lado)
                Seccion(Frases.carteles.seguirViendo) {
                    LazyRow(
                        state = fila,
                        contentPadding = PaddingValues(horizontal = Lado),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Una tarjeta por título (`SeguirViendo.fila`): la clave no se repite.
                        items(seguir, key = { it.titulo.clave }) { tarjeta ->
                            val titulo = tarjeta.titulo
                            val ficha = titulo.ficha()
                            TarjetaEnCurso(
                                ancho = anchoSeguir,
                                url = titulo.fondo ?: titulo.cartel,
                                titulo = titulo.titulo,
                                // En pantalla, lo corto con su icono o su barra; TalkBack lee la frase de C7 o C8.
                                detalle = when (tarjeta) {
                                    is TarjetaSeguir.AMedias ->
                                        SeguirViendo.corto(tarjeta.enCurso, enLaTele[titulo.clave]).orEmpty()
                                    is TarjetaSeguir.Siguiente -> detalleSiguiente(tarjeta.episodio, Instant.now())
                                },
                                descripcion = when (tarjeta) {
                                    is TarjetaSeguir.AMedias -> SeguirViendo.detalle(tarjeta.enCurso, enLaTele[titulo.clave])
                                    is TarjetaSeguir.Siguiente -> descripcionSiguiente(tarjeta.episodio, Instant.now())
                                },
                                progreso = (tarjeta as? TarjetaSeguir.AMedias)?.enCurso?.progreso,
                                siguiente = tarjeta is TarjetaSeguir.Siguiente,
                                onClick = { onReproducir(tarjeta) }.takeIf { ficha != null || titulo.ids.imdb != null },
                                onLongClick = { onMasSeguir(tarjeta) },
                            )
                        }
                    }
                }
            }
        }
        // Debajo de Seguir viendo, las recomendaciones del día, como el Inicio de la tele y de Windows.
        // La de temporada («Películas de Navidad») va la segunda de las recomendaciones, solo en sus fechas.
        val temporada: LazyListScope.() -> Unit = {
            deTemporada?.let { fila -> item(key = "ideas:temporada") { FilaIdeas(fila, anchoIdea, temporadasEnLaTele, onFicha, if (fila.clase is ClaseFila.TemporadaNueva) onMasEstreno else onMas) } }
        }
        when (ideas) {
            is EstadoIdeas.Datos -> {
                if (ideas.aviso != null && aviso == null) item(key = "ideas:aviso") { Banda(ideas.aviso.texto) }
                // Con el índice: dos «Porque viste» del mismo título darían la misma clave y la lista se cae.
                itemsIndexed(ideas.filas.take(1), key = { i, f -> "ideas:$i:" + tituloFila(f.clase) }) { _, fila ->
                    FilaIdeas(fila, anchoIdea, temporadasEnLaTele, onFicha, if (fila.clase is ClaseFila.TemporadaNueva) onMasEstreno else onMas)
                }
                temporada()
                itemsIndexed(ideas.filas.drop(1), key = { i, f -> "ideas:${i + 1}:" + tituloFila(f.clase) }) { _, fila ->
                    FilaIdeas(fila, anchoIdea, temporadasEnLaTele, onFicha, if (fila.clase is ClaseFila.TemporadaNueva) onMasEstreno else onMas)
                }
            }
            EstadoIdeas.Cargando -> item(key = "ideas:cargando") { FilaEsqueleto(Frases.carteles.paraTi, anchoIdea) }
            is EstadoIdeas.Error -> {
                if (aviso == null && inicio?.sinConexion != true) item(key = "ideas:error") { Banda(ideas.mensaje) }
                temporada()
            }
            else -> temporada()
        }
        if (semana.isNotEmpty()) {
            item(key = "semana") {
                Seccion(Frases.inicio.episodiosDeLaSemana) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        semana.forEach { e -> FilaSemana(e, onFicha) { onMasEstreno(e.titulo) } }
                    }
                }
            }
        }
        if (proximos.isNotEmpty()) {
            item(key = "proximos") {
                val hoy = LocalDate.now(ZONA)
                Seccion(Frases.inicio.proximosEstrenos) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        proximos.forEach { FilaEstreno(it, hoy, onFicha) }
                    }
                }
            }
        }
        if (inicio != null && inicio.ultimos.isNotEmpty()) {
            item(key = "ultimos") {
                Seccion(Frases.inicio.loUltimo, "Trakt", onAbrir = onHistorial) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = Lado),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(inicio.ultimos, key = { it.titulo.clave }) { visto ->
                            val ficha = visto.titulo.ficha()
                            Cartel(
                                url = visto.titulo.cartel,
                                titulo = visto.titulo.titulo,
                                logoPlataforma = plataformaDelCartel(visto.titulo)?.let(::urlLogo),
                                pie = null,
                                ancho = AnchoUltimo,
                                onClick = ficha?.let { { onFicha(it) } },
                                onLongClick = { onMas(visto.titulo) },
                                descripcion = descripcionCartel(visto.titulo, null),
                                enLista = visto.titulo.clave in LocalEnTuLista.current,
                                vista = visto.titulo.clave in LocalVistos.current,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** «Sin conexión · actualizado hace 2 h» o la causa de un fallo, sin color: no viene de otra persona. */
@Composable
private fun Banda(texto: String, onReintentar: (() -> Unit)? = null) {
    Row(
        Modifier.padding(horizontal = Lado).fillMaxWidth()
            .translucido(RoundedCornerShape(Formas.Pequeno), conTexto = true).padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Texto(
            texto, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
        )
        if (onReintentar != null) TextButton(onClick = onReintentar) { Texto(Frases.cuentas.reintentar, estilo = MaterialTheme.typography.labelLarge) }
    }
}

/**
 * Título de sección («Lo último que has visto» y, en gris, de dónde sale) y su contenido. Con [onAbrir], el título
 * lleva una flecha y se toca entero (Historial).
 */
@Composable
private fun Seccion(titulo: String, origen: String? = null, onAbrir: (() -> Unit)? = null, contenido: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth()
                .then(if (onAbrir != null) Modifier.clickable(onClickLabel = Frases.historial.abrir, role = Role.Button, onClick = onAbrir) else Modifier)
                .padding(horizontal = Lado),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Con la letra grande, «Trakt» baja detrás del título en vez de quedarse al borde.
            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Texto(titulo, estilo = MaterialTheme.typography.titleMedium)
                if (origen != null) Texto(origen, color = Colores.Texto3, estilo = MaterialTheme.typography.titleMedium)
            }
            if (onAbrir != null) Icono(Iconos.Ir, null, color = Colores.Texto2)
        }
        contenido()
    }
}

/** Un episodio de la semana: el día en dos líneas, la miniatura 16:9, título y «Plataforma · 09:00», y el logo. */
@Composable
private fun FilaSemana(semana: EpisodioSemana, onFicha: (Ruta.Ficha) -> Unit, onMas: () -> Unit) {
    // La ficha se abre en ese episodio, con el número que se lee en la fila.
    val ficha = semana.titulo.ficha()?.copy(temporada = semana.ensenado.temporada, episodio = semana.ensenado.numero)
    val plataforma = semana.titulo.plataformas.firstOrNull()
    Row(
        Modifier.fillMaxWidth()
            .then(if (ficha != null) Modifier.combinedClickable(
                onClickLabel = Frases.inicio.abrirEnEsteEpisodio, role = Role.Button,
                onLongClickLabel = Frases.navegacion.masAcciones, onLongClick = onMas,
            ) { onFicha(ficha) } else Modifier)
            .padding(horizontal = Lado, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Ancho mínimo, no fijo: con la letra al 200 % «mié» no cabe en 40 dp.
        Column(Modifier.widthIn(min = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Texto(diaCorto(semana.emision), color = Colores.Texto2, estilo = MaterialTheme.typography.bodySmall, maxLines = 1)
            Texto(diaDelMes(semana.emision), estilo = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        val miniatura = semana.titulo.fondo ?: semana.titulo.cartel
        Box(Modifier.width(AnchoMiniatura).aspectRatio(16f / 9f).clip(RoundedCornerShape(Formas.Marca)).background(Colores.Superficie)) {
            if (miniatura != null) Imagen(miniatura, null, Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f)) {
            Texto(tituloSemana(semana), estilo = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Texto(pieSemana(semana), color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, maxLines = 1)
        }
        if (plataforma != null) {
            Imagen(plataforma.logoUrl, plataforma.nombre, Modifier.size(20.dp).clip(RoundedCornerShape(Formas.Marca)))
        }
    }
}

/** Un estreno que viene: la miniatura 16:9, el nombre, «T3 · 14 de marzo · en 4 meses» y el logo. */
@Composable
private fun FilaEstreno(estreno: Estreno, hoy: LocalDate, onFicha: (Ruta.Ficha) -> Unit) {
    val ficha = estreno.titulo.ficha()
    val plataforma = estreno.titulo.plataformas.firstOrNull()
    Row(
        Modifier.fillMaxWidth()
            .then(if (ficha != null) Modifier.clickable(onClickLabel = Frases.navegacion.abrirLaFicha, role = Role.Button) { onFicha(ficha) } else Modifier)
            .padding(horizontal = Lado, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val miniatura = estreno.titulo.fondo ?: estreno.titulo.cartel
        Box(Modifier.width(AnchoMiniatura).aspectRatio(16f / 9f).clip(RoundedCornerShape(Formas.Marca)).background(Colores.Superficie)) {
            if (miniatura != null) Imagen(miniatura, null, Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f)) {
            Texto(estreno.titulo.titulo, estilo = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Texto("${detalleEstreno(estreno)} · ${cuantoFalta(estreno.fecha, hoy)}", color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, maxLines = 1)
        }
        if (plataforma != null) {
            Imagen(plataforma.logoUrl, plataforma.nombre, Modifier.size(20.dp).clip(RoundedCornerShape(Formas.Marca)))
        }
    }
}

private val ZONA: ZoneId get() = RegionEnUso.actual.zona

/** Los esqueletos ocupan lo mismo que lo primero que llega (Seguir viendo y dos filas de ideas): al llegar, nada salta. */
@Composable
private fun Esqueletos(margen: PaddingValues) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = margen.calculateTopPadding() + 8.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Seccion(Frases.carteles.seguirViendo) {
            // Sin dejar que la fila encoja la segunda tarjeta: se sale por la derecha, como la de verdad.
            Row(
                Modifier.horizontalScroll(rememberScrollState(), enabled = false).padding(horizontal = Lado),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                repeat(2) {
                    Esqueleto(RoundedCornerShape(Formas.Pequeno), Modifier.width(anchoSeguirViendo(Lado)).aspectRatio(16f / 9f))
                }
            }
        }
        val ancho = anchoCartelIdea()
        FilaEsqueleto(Frases.carteles.paraTi, ancho)
        FilaEsqueleto(Frases.inicio.estaSemana, ancho)
        Spacer(Modifier.height(margen.calculateBottomPadding()))
    }
}

private val EJEMPLO = Inicio(
    enCurso = listOf(
        EnCurso(Titulo(Tipo.SERIE, Ids(16), "Planta cuarta"), Episodio(2, 4, null, 80), 0.4f, Instant.EPOCH),
        EnCurso(Titulo(Tipo.PELICULA, Ids(15), "Marea: Parte dos", duracionMin = 167), null, 0.57f, Instant.EPOCH),
    ),
    semana = listOf(
        EpisodioSemana(
            Titulo(Tipo.SERIE, Ids(16), "Planta cuarta", plataformas = listOf(Plataformas.porId(350)!!)),
            Episodio(2, 5, null, null), Instant.parse("2026-10-28T08:00:00Z"),
        ),
    ),
    ultimos = listOf(Visto(Titulo(Tipo.SERIE, Ids(null, trakt = 1), "El plan"), null, Instant.EPOCH)),
    actualizadoEn = Instant.EPOCH,
    sinConexion = true,
)

private val SEGUIR_EJEMPLO = SeguirViendo.fila(
    EJEMPLO.enCurso,
    listOf(TarjetaSeguir.Siguiente(Titulo(Tipo.SERIE, Ids(17), "Kumo no Ie"), EpisodioTele(2, 8, null), Instant.EPOCH)),
)

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, heightDp = 760)
@Composable
private fun VistaInicio() = TemaBalooTV {
    ContenidoInicio(EstadoInicio.Datos(EJEMPLO), false, {}, {}, {}, {}, {}, {}, SEGUIR_EJEMPLO)
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, heightDp = 760)
@Composable
private fun VistaInicioCargando() = TemaBalooTV {
    ContenidoInicio(EstadoInicio.Cargando, false, {}, {}, {}, {}, {}, {})
}

/**
 * Lo que pone una tarjeta de Seguir viendo: lo que está a medias (en la numeración de la tele, que es la de los addons;
 * Trakt numera a su manera) o el siguiente episodio. Retoma donde diga Trakt.
 */
private fun peticionDe(tarjeta: TarjetaSeguir, enLaTele: Map<String, Episodio>): PeticionReproduccion? = when (tarjeta) {
    is TarjetaSeguir.AMedias -> {
        val e = tarjeta.enCurso.episodio?.let { enLaTele[tarjeta.titulo.clave] ?: it }
        Reproducir.peticion(tarjeta.titulo, e?.let { EpisodioTele(it.temporada, it.numero, it.nombre, it.duracionMin) })
    }
    is TarjetaSeguir.Siguiente -> Reproducir.peticion(tarjeta.titulo, tarjeta.episodio)
}

/** El cartel de las filas de ideas crece con la ventana, como en el Catálogo. */
@Composable
private fun anchoCartelIdea(): Dp = when (LocalDiseno.current.ancho) {
    Ancho.COMPACTO -> 104.dp
    Ancho.MEDIO -> 120.dp
    Ancho.EXPANDIDO -> 136.dp
}.conTamanoDeCartel()

/**
 * Una fila de recomendaciones: temporada nueva, «Para ti», «Porque viste…», lo de la semana y lo del mes. Tocar un
 * cartel abre la ficha; la pulsación larga, la hoja de acciones.
 */
@Composable
private fun FilaIdeas(
    fila: FilaIdeas,
    ancho: Dp,
    temporadasEnLaTele: Map<String, Int>,
    onFicha: (Ruta.Ficha) -> Unit,
    onMas: (Titulo) -> Unit,
) {
    val temporadas = (fila.clase as? ClaseFila.TemporadaNueva)?.temporadas
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Texto(
            tituloFila(fila.clase), estilo = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = Lado).semantics { heading() },
        )
        LazyRow(contentPadding = PaddingValues(horizontal = Lado), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(fila.titulos, key = { it.clave }) { titulo ->
                val ficha = titulo.ficha()
                Cartel(
                    url = titulo.cartel,
                    titulo = titulo.titulo,
                    logoPlataforma = plataformaDelCartel(titulo)?.let(::urlLogo),
                    // En la temporada nueva, cuál: con la numeración de la tele en cuanto se sepa.
                    pie = temporadas?.get(titulo.clave)?.let { pieTemporada(temporadasEnLaTele[titulo.clave] ?: it) },
                    ancho = ancho,
                    onClick = ficha?.let { { onFicha(it) } },
                    onLongClick = { onMas(titulo) },
                    descripcion = descripcionCartel(titulo, null),
                    enLista = titulo.clave in LocalEnTuLista.current,
                    vista = titulo.clave in LocalVistos.current,
                    para = remember(titulo) { titulo.paraCartel() },
                )
            }
        }
    }
}

/** Una fila de carteles por llegar, con su título: ocupa lo mismo que la de verdad. */
@Composable
private fun FilaEsqueleto(titulo: String, ancho: Dp) {
    Seccion(titulo) {
        Row(
            Modifier.horizontalScroll(rememberScrollState(), enabled = false).padding(horizontal = Lado),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            repeat(6) { Esqueleto(RoundedCornerShape(Formas.Pequeno), Modifier.width(ancho).aspectRatio(2f / 3f)) }
        }
    }
}
