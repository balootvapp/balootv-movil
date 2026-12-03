package app.balootv.movil.ui.inicio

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.balootv.movil.dominio.EnCurso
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
import app.balootv.movil.ui.componentes.Esqueleto
import app.balootv.movil.ui.componentes.Icono
import app.balootv.movil.ui.componentes.Iconos
import app.balootv.movil.ui.componentes.Imagen
import app.balootv.movil.ui.componentes.PantallaConMarco
import app.balootv.movil.ui.componentes.translucido
import androidx.compose.material3.Badge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import app.balootv.movil.ui.componentes.ConHojaAcciones
import app.balootv.movil.ui.componentes.TarjetaEnCurso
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

private val AnchoEnCurso = 280.dp
private val AnchoUltimo = 66.dp
private val AnchoMiniatura = 52.dp

/**
 * Inicio: Seguir viendo en 16:9, Esta semana, Próximos estrenos y Lo último que has visto, todo de Room. Tirar hacia abajo
 * pide a Trakt. [onFicha] abre la ficha de un título con id de TMDB; los que no lo tienen no reaccionan. La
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
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val refrescando by viewModel.refrescando.collectAsStateWithLifecycle()
    val enLaTele by viewModel.enLaTele.collectAsStateWithLifecycle()
    val seguir by viewModel.seguir.collectAsStateWithLifecycle()
    val proximos by viewModel.proximos.collectAsStateWithLifecycle()
    // Al volver a la pestaña o a la app, Seguir viendo con lo último de la tele.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.alEntrar() }
    val contexto = LocalContext.current
    val puerta = rememberPuerta(onAjustes, onHoja)
    // Tocar una tarjeta de Seguir viendo la reproduce; la ficha queda en la hoja de la pulsación larga.
    Box(Modifier.fillMaxSize()) {
    ConHojaAcciones(onHoja, primera = { t -> t.ficha()?.let { f -> DeEsaVez("Abrir la ficha") { onFicha(f) } } }) { abrir ->
        ContenidoInicio(
            estado, refrescando, onAjustes, onVincular, onFicha, abrir, viewModel::refrescar, seguir, enLaTele, proximos,
            onHistorial,
            onReproducir = { tarjeta ->
                val p = peticionDe(tarjeta, enLaTele)
                if (p != null) puerta.comprobar { Reproducir.abrir(contexto, p) } else tarjeta.titulo.ficha()?.let(onFicha)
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
    onRefrescar: () -> Unit,
    seguir: List<TarjetaSeguir> = emptyList(),
    enLaTele: Map<String, Episodio> = emptyMap(),
    proximos: List<Estreno> = emptyList(),
    onHistorial: () -> Unit = {},
    onReproducir: (TarjetaSeguir) -> Unit = {},
) {
    val primera = seguir.firstOrNull()?.titulo
    PantallaConMarco(
        titulo = "Inicio",
        imagen = primera?.let { it.fondo ?: it.cartel },
        grande = true,
        acciones = { IconButton(onClick = onAjustes) { Icono(Iconos.Ajustes, "Ajustes", color = LocalContentColor.current) } },
    ) { margen ->
        when (estado) {
            EstadoInicio.SinTrakt ->
                VacioDesplazable(margen, "Vincula Trakt en Ajustes para ver aquí lo que estás viendo. Mientras, busca lo que quieras en Buscar", "Ir a Ajustes", onAjustes)
            EstadoInicio.SesionCaducada ->
                VacioDesplazable(margen, "Trakt ha cerrado la sesión. Vuelve a vincular.", "Vincular", onVincular)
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
                        is EstadoInicio.Vacio ->
                            VacioDesplazable(margen, "Todavía no hay nada a medias. Lo que empieces a ver aparecerá aquí.")
                        is EstadoInicio.Error -> VacioDesplazable(margen, estado.mensaje, "Reintentar", onRefrescar)
                        is EstadoInicio.Datos -> Filas(margen, estado, seguir, enLaTele, proximos, onFicha, onMas, onHistorial, onReproducir)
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
    datos: EstadoInicio.Datos,
    seguir: List<TarjetaSeguir>,
    enLaTele: Map<String, Episodio>,
    proximos: List<Estreno>,
    onFicha: (Ruta.Ficha) -> Unit,
    onMas: (Titulo) -> Unit,
    onHistorial: () -> Unit,
    onReproducir: (TarjetaSeguir) -> Unit,
) {
    val inicio = datos.inicio
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = margen.calculateTopPadding() + 8.dp, bottom = margen.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        if (inicio.sinConexion) {
            item(key = "sinconexion") { Banda(bandaSinConexion(inicio.actualizadoEn, Instant.now())) }
        }
        if (datos.aviso != null) {
            item(key = "aviso") { Banda(datos.aviso) }
        }
        if (seguir.isNotEmpty()) {
            item(key = "encurso") {
                // Los siguientes llegan de uno en uno; la fila se quedaría en la tarjeta que ya estaba y escondería a
                // la izquierda la nueva, que es la más reciente. Si llega una delante, se vuelve al principio.
                val fila = rememberLazyListState()
                val primera = seguir.first().titulo.clave
                LaunchedEffect(primera) { if (!fila.isScrollInProgress) fila.scrollToItem(0) }
                Seccion("Seguir viendo") {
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
                                url = titulo.fondo ?: titulo.cartel,
                                titulo = titulo.titulo,
                                // En pantalla, lo corto con su icono o su barra; TalkBack lee la frase de C7 o C8.
                                detalle = when (tarjeta) {
                                    is TarjetaSeguir.AMedias ->
                                        SeguirViendo.corto(tarjeta.enCurso, enLaTele[titulo.clave]).orEmpty()
                                    is TarjetaSeguir.Siguiente -> tarjeta.episodio.etiqueta
                                },
                                descripcion = when (tarjeta) {
                                    is TarjetaSeguir.AMedias -> SeguirViendo.detalle(tarjeta.enCurso, enLaTele[titulo.clave])
                                    is TarjetaSeguir.Siguiente -> SeguirViendo.siguiente(tarjeta.episodio.etiqueta)
                                },
                                progreso = (tarjeta as? TarjetaSeguir.AMedias)?.enCurso?.progreso,
                                siguiente = tarjeta is TarjetaSeguir.Siguiente,
                                onClick = { onReproducir(tarjeta) }.takeIf { ficha != null || titulo.ids.imdb != null },
                                onLongClick = { onMas(titulo) },
                            )
                        }
                    }
                }
            }
        }
        if (inicio.semana.isNotEmpty()) {
            item(key = "semana") {
                Seccion("Esta semana") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        inicio.semana.forEach { FilaSemana(it, onFicha) }
                    }
                }
            }
        }
        if (proximos.isNotEmpty()) {
            item(key = "proximos") {
                val hoy = LocalDate.now(MADRID)
                Seccion("Próximos estrenos") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        proximos.forEach { FilaEstreno(it, hoy, onFicha) }
                    }
                }
            }
        }
        if (inicio.ultimos.isNotEmpty()) {
            item(key = "ultimos") {
                Seccion("Lo último que has visto", "Trakt", onAbrir = onHistorial) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = Lado),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(inicio.ultimos, key = { it.titulo.clave }) { visto ->
                            val ficha = visto.titulo.ficha()
                            Cartel(
                                url = visto.titulo.cartel,
                                titulo = visto.titulo.titulo,
                                logoPlataforma = visto.titulo.plataformas.firstOrNull()?.logoUrl,
                                pie = null,
                                ancho = AnchoUltimo,
                                onClick = ficha?.let { { onFicha(it) } },
                                onLongClick = { onMas(visto.titulo) },
                                descripcion = descripcionCartel(visto.titulo, null),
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
private fun Banda(texto: String) {
    Texto(
        texto, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(horizontal = Lado).fillMaxWidth()
            .translucido(RoundedCornerShape(Formas.Pequeno), conTexto = true).padding(horizontal = 12.dp, vertical = 8.dp),
    )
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
                .then(if (onAbrir != null) Modifier.clickable(onClickLabel = "Abrir el historial", role = Role.Button, onClick = onAbrir) else Modifier)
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
private fun FilaSemana(semana: EpisodioSemana, onFicha: (Ruta.Ficha) -> Unit) {
    val ficha = semana.titulo.ficha()
    val plataforma = semana.titulo.plataformas.firstOrNull()
    Row(
        Modifier.fillMaxWidth()
            .then(if (ficha != null) Modifier.clickable(onClickLabel = "Abrir la ficha", role = Role.Button) { onFicha(ficha) } else Modifier)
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
            .then(if (ficha != null) Modifier.clickable(onClickLabel = "Abrir la ficha", role = Role.Button) { onFicha(ficha) } else Modifier)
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

private val MADRID: ZoneId = ZoneId.of("Europe/Madrid")

/** Los esqueletos ocupan lo mismo que las tres secciones con datos, con sus títulos: al llegar, nada salta. */
@Composable
private fun Esqueletos(margen: PaddingValues) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = margen.calculateTopPadding() + 8.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Seccion("Seguir viendo") {
            // Sin dejar que la fila encoja la segunda tarjeta: se sale por la derecha, como la de verdad.
            Row(
                Modifier.horizontalScroll(rememberScrollState(), enabled = false).padding(horizontal = Lado),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                repeat(2) {
                    Esqueleto(RoundedCornerShape(Formas.Pequeno), Modifier.width(AnchoEnCurso).aspectRatio(16f / 9f))
                }
            }
        }
        Seccion("Esta semana") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(3) {
                    Row(
                        Modifier.padding(horizontal = Lado, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Esqueleto(RoundedCornerShape(Formas.Marca), Modifier.width(40.dp).height(36.dp))
                        Esqueleto(RoundedCornerShape(Formas.Marca), Modifier.width(AnchoMiniatura).aspectRatio(16f / 9f))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Esqueleto(RoundedCornerShape(Formas.Marca), Modifier.fillMaxWidth(0.7f).height(16.dp))
                            Esqueleto(RoundedCornerShape(Formas.Marca), Modifier.fillMaxWidth(0.4f).height(12.dp))
                        }
                    }
                }
            }
        }
        Seccion("Lo último que has visto", "Trakt") {
            Row(Modifier.padding(horizontal = Lado), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(4) {
                    Esqueleto(RoundedCornerShape(Formas.Pequeno), Modifier.width(AnchoUltimo).aspectRatio(2f / 3f))
                }
            }
        }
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
    ContenidoInicio(EstadoInicio.Datos(EJEMPLO), false, {}, {}, {}, {}, {}, SEGUIR_EJEMPLO)
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, heightDp = 760)
@Composable
private fun VistaInicioCargando() = TemaBalooTV {
    ContenidoInicio(EstadoInicio.Cargando, false, {}, {}, {}, {}, {})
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
    is TarjetaSeguir.Siguiente -> Reproducir.peticion(tarjeta.titulo, tarjeta.episodio, posicionMs = 0)
}
