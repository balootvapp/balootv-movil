package app.balootv.movil.ui.historial

import app.balootv.cerebro.textos.Frases
import app.balootv.movil.ui.componentes.rememberRetenido
import app.balootv.movil.ui.componentes.translucido
import app.balootv.movil.ui.componentes.PantallaConMarco
import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.balootv.movil.dominio.EntradaHistorial
import app.balootv.movil.dominio.Episodio
import app.balootv.movil.dominio.FilaHistorial
import app.balootv.movil.dominio.FiltroIdeas
import app.balootv.movil.dominio.Historial
import app.balootv.movil.dominio.Ids
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.ui.Ruta
import app.balootv.movil.ui.componentes.Campo
import app.balootv.movil.ui.componentes.DeEsaVez
import app.balootv.movil.ui.componentes.Esqueleto
import app.balootv.movil.ui.componentes.HojaAccionesTitulo
import app.balootv.movil.ui.componentes.CartelDeHoja
import app.balootv.movil.ui.componentes.Icono
import app.balootv.movil.ui.componentes.Iconos
import app.balootv.movil.ui.componentes.Imagen
import app.balootv.movil.ui.componentes.Vacio
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.Movimiento
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Texto
import java.time.Instant
import java.time.ZoneId

/** Margen de los lados, como el lienzo (18 px). */
private val Lado = 18.dp

private val AnchoCartel = 44.dp

/** Lo que se ha elegido con la pulsación larga: el título y las veces que desmarcaría. */
private class Elegido(val titulo: Titulo, val ids: List<Long>)

/**
 * Historial (tocando «Lo último que has visto» de Inicio): todo lo visto en Trakt por meses, con el filtro de Ideas y
 * un buscador por título. Los episodios de una serie el mismo día van en una fila que se despliega. Tocar abre la ficha;
 * la pulsación larga, la hoja de siempre con «Marcar como no visto» de esa vez.
 */
@Composable
fun PantallaHistorial(
    onAtras: () -> Unit,
    onFicha: (Ruta.Ficha) -> Unit,
    onAjustes: () -> Unit,
    onVincular: () -> Unit,
    viewModel: HistorialViewModel = hiltViewModel(),
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val filtro by viewModel.filtro.collectAsStateWithLifecycle()
    val busqueda by viewModel.busqueda.collectAsStateWithLifecycle()
    val enLaTele by viewModel.enLaTele.collectAsStateWithLifecycle()
    var elegido by rememberRetenido<Elegido?>(null)
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().then(if (elegido != null) Modifier.clearAndSetSemantics {} else Modifier)) {
            ContenidoHistorial(
                estado, filtro, busqueda, enLaTele,
                onAtras = onAtras,
                onAjustes = onAjustes,
                onVincular = onVincular,
                onFicha = onFicha,
                onMas = { titulo, ids -> elegido = Elegido(titulo, ids) },
                onFiltro = viewModel::elegir,
                onBuscar = viewModel::buscar,
                onReintentar = viewModel::actualizar,
                onNumerar = viewModel::numerar,
            )
        }
        val actual = elegido
        HojaAccionesTitulo(
            actual?.titulo?.let { CartelDeHoja(it) },
            onCerrar = { elegido = null },
            deEsaVez = actual?.let { vez ->
                DeEsaVez(if (vez.ids.size == 1) Frases.acciones.marcarComoNoVisto else Frases.historial.marcarNoVistos, quitaVisto = true) {
                    vez.ids.forEach(viewModel::quitar)
                }
            },
        )
    }
}

@Composable
private fun ContenidoHistorial(
    estado: EstadoHistorial,
    filtro: FiltroIdeas,
    busqueda: String,
    enLaTele: Map<Long, Episodio>,
    onAtras: () -> Unit,
    onAjustes: () -> Unit,
    onVincular: () -> Unit,
    onFicha: (Ruta.Ficha) -> Unit,
    onMas: (Titulo, List<Long>) -> Unit,
    onFiltro: (FiltroIdeas) -> Unit,
    onBuscar: (String) -> Unit,
    onReintentar: () -> Unit,
    onNumerar: (List<EntradaHistorial>) -> Unit,
) {
    PantallaConMarco(titulo = Frases.historial.historial, onAtras = onAtras) { margen ->
        // Con la búsqueda y los filtros debajo de la barra, la lista solo necesita el margen de abajo.
        val abajo = PaddingValues(bottom = margen.calculateBottomPadding())
        Column(Modifier.fillMaxSize()) {
            when (estado) {
                EstadoHistorial.SinTrakt ->
                    VacioDesplazable(margen, Frases.historial.vinculaTrakt, Frases.navegacion.irAAjustes, onAjustes)
                EstadoHistorial.SesionCaducada ->
                    VacioDesplazable(margen, Frases.cuentas.sesionCerrada("Trakt"), Frases.ajustes.vincular, onVincular)
                EstadoHistorial.Cargando -> Esqueletos(margen)
                EstadoHistorial.Vacio -> VacioDesplazable(margen, Frases.historial.vacio)
                is EstadoHistorial.Error -> VacioDesplazable(margen, estado.mensaje, Frases.cuentas.reintentar, onReintentar)
                is EstadoHistorial.Datos -> {
                    Campo(
                        busqueda, onBuscar, Frases.historial.buscar,
                        modifier = Modifier.padding(top = margen.calculateTopPadding()).padding(horizontal = Lado, vertical = 8.dp),
                        icono = Iconos.Buscar,
                        imeAction = ImeAction.Search,
                        capitalizacion = KeyboardCapitalization.Sentences,
                        onListo = {},
                    )
                    Filtros(filtro, onFiltro)
                    if (estado.meses.isEmpty()) {
                        VacioDesplazable(abajo, textoSinResultados(filtro, busqueda))
                    } else {
                        Lista(abajo, estado, enLaTele, onFicha, onMas, onNumerar)
                    }
                }
            }
        }
    }
}

/** El vacío de Baloo dentro de algo que se desplaza: con la letra al 200 % no se corta. */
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

private fun FilaHistorial.clave(): String = when (this) {
    is FilaHistorial.Pelicula -> "p${entrada.id}"
    is FilaHistorial.Episodios -> "e${entradas.first().id}"
}

@Composable
private fun Lista(
    margen: PaddingValues,
    datos: EstadoHistorial.Datos,
    enLaTele: Map<Long, Episodio>,
    onFicha: (Ruta.Ficha) -> Unit,
    onMas: (Titulo, List<Long>) -> Unit,
    onNumerar: (List<EntradaHistorial>) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 4.dp, bottom = margen.calculateBottomPadding())) {
        if (datos.sinConexion) {
            item(key = "sinconexion") { Banda(Frases.historial.sinConexion) }
        }
        if (datos.aviso != null) {
            item(key = "aviso") { Banda(datos.aviso.texto) }
        }
        datos.meses.forEach { mes ->
            item(key = "mes-${mes.mes}") {
                Texto(
                    nombreMes(mes.mes), estilo = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = Lado, end = Lado, top = 18.dp, bottom = 6.dp).semantics { heading() },
                )
            }
            items(mes.filas, key = { it.clave() }) { fila ->
                when (fila) {
                    is FilaHistorial.Pelicula -> FilaPelicula(fila.entrada, onFicha, onMas)
                    is FilaHistorial.Episodios -> {
                        LaunchedEffect(fila.entradas) { onNumerar(fila.entradas) }
                        FilaEpisodios(fila, enLaTele, onFicha, onMas)
                    }
                }
            }
        }
    }
}

/** El cartel pequeño, el título y dos líneas grises; tocar abre la ficha y la pulsación larga, la hoja. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Fila(
    titulo: Titulo,
    linea: String,
    pie: String,
    onClick: (() -> Unit)?,
    etiquetaClick: String,
    onLongClick: () -> Unit,
    final: @Composable () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth()
            .combinedClickable(
                onClickLabel = etiquetaClick,
                role = Role.Button,
                onLongClickLabel = Frases.navegacion.masAcciones,
                onLongClick = onLongClick,
                onClick = onClick ?: {},
            )
            .padding(horizontal = Lado, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.width(AnchoCartel).aspectRatio(2f / 3f).clip(RoundedCornerShape(Formas.Marca)).background(Colores.Superficie)) {
            titulo.cartel?.let { Imagen(it, null, Modifier.fillMaxSize()) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Texto(linea, estilo = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Texto(pie, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        final()
    }
}

@Composable
private fun FilaPelicula(entrada: EntradaHistorial, onFicha: (Ruta.Ficha) -> Unit, onMas: (Titulo, List<Long>) -> Unit) {
    val ficha = entrada.titulo.ficha()
    Fila(
        entrada.titulo, entrada.titulo.titulo, diaYHora(entrada.vistoEn),
        onClick = ficha?.let { { onFicha(it) } }, etiquetaClick = Frases.navegacion.abrirLaFicha,
        onLongClick = { onMas(entrada.titulo, listOf(entrada.id)) },
    )
}

/** Un episodio: «T2 · E7 · nombre» y la fecha. Varios del mismo día: «3 episodios» y se despliegan al tocar. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FilaEpisodios(
    fila: FilaHistorial.Episodios,
    enLaTele: Map<Long, Episodio>,
    onFicha: (Ruta.Ficha) -> Unit,
    onMas: (Titulo, List<Long>) -> Unit,
) {
    val ficha = fila.serie.ficha()
    fun episodio(entrada: EntradaHistorial): Episodio = enLaTele[entrada.id] ?: entrada.episodio!!
    if (fila.entradas.size == 1) {
        val entrada = fila.entradas.single()
        Fila(
            fila.serie, fila.serie.titulo, "${lineaEpisodio(episodio(entrada))}\n${diaYHora(entrada.vistoEn)}",
            onClick = ficha?.let { { onFicha(it) } }, etiquetaClick = Frases.navegacion.abrirLaFicha,
            onLongClick = { onMas(fila.serie, listOf(entrada.id)) },
        )
        return
    }
    var abierta by rememberSaveable(fila.entradas.first().id) { mutableStateOf(false) }
    Column {
        Fila(
            fila.serie, "${fila.serie.titulo} · ${cuantosEpisodios(fila.entradas.size)}", diaYMes(fila.dia),
            onClick = { abierta = !abierta }, etiquetaClick = if (abierta) Frases.historial.plegar else Frases.historial.desplegar,
            onLongClick = { onMas(fila.serie, fila.entradas.map { it.id }) },
        ) {
            Icono(Iconos.Desplegar, null, color = Colores.Texto2, modifier = Modifier.rotate(if (abierta) 180f else 0f))
        }
        AnimatedVisibility(abierta, enter = expandVertically(Movimiento.transicion()), exit = shrinkVertically(Movimiento.transicion())) {
            Column {
                fila.entradas.forEach { entrada ->
                    Row(
                        Modifier.fillMaxWidth()
                            .combinedClickable(
                                onClickLabel = Frases.navegacion.abrirLaFicha,
                                role = Role.Button,
                                onLongClickLabel = Frases.navegacion.masAcciones,
                                onLongClick = { onMas(fila.serie, listOf(entrada.id)) },
                                onClick = { ficha?.let(onFicha) },
                            )
                            .heightIn(min = 48.dp)
                            .padding(start = Lado + AnchoCartel + 12.dp, end = Lado, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Texto(
                            lineaEpisodio(episodio(entrada)), estilo = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Texto(hora(entrada.vistoEn), color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** «Sin conexión…» o una causa, sin color. */
@Composable
private fun Banda(texto: String) {
    Texto(
        texto, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(horizontal = Lado, vertical = 4.dp).fillMaxWidth()
            .translucido(RoundedCornerShape(Formas.Pequeno), conTexto = true).padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

/** Del alto de las filas, con la frase de la primera descarga: puede tardar si el historial es largo. */
@Composable
private fun Esqueletos(margen: PaddingValues) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState(), enabled = false).padding(top = margen.calculateTopPadding())) {
        Texto(
            Frases.historial.descargando, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = Lado, vertical = 12.dp),
        )
        Esqueleto(RoundedCornerShape(Formas.Marca), Modifier.padding(start = Lado, top = 8.dp, bottom = 8.dp).width(140.dp).height(20.dp))
        repeat(7) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Lado, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Esqueleto(RoundedCornerShape(Formas.Marca), Modifier.width(AnchoCartel).aspectRatio(2f / 3f))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Esqueleto(RoundedCornerShape(Formas.Marca), Modifier.fillMaxWidth(0.7f).height(18.dp))
                    Esqueleto(RoundedCornerShape(Formas.Marca), Modifier.fillMaxWidth(0.35f).height(14.dp))
                }
            }
        }
    }
}

private val SERIE_ANIME = Titulo(Tipo.SERIE, Ids(17), "Kumo no Ie")
private val EJEMPLO = EstadoHistorial.Datos(
    Historial.agrupar(
        listOf(
            EntradaHistorial(4, Titulo(Tipo.PELICULA, Ids(1), "La marea alta"), null, Instant.parse("2026-10-31T21:14:00Z")),
            EntradaHistorial(3, SERIE_ANIME, Episodio(1, 21, "La casa de las nubes", 24), Instant.parse("2026-10-30T21:40:00Z")),
            EntradaHistorial(2, SERIE_ANIME, Episodio(1, 20, "El tren de las seis", 24), Instant.parse("2026-10-30T21:10:00Z")),
            EntradaHistorial(1, Titulo(Tipo.SERIE, Ids(13), "Los Ferrán"), Episodio(1, 3, "El invitado", 58), Instant.parse("2026-09-23T12:46:00Z")),
        ),
        FiltroIdeas.Todo, "", ZoneId.of("Europe/Madrid"),
    ),
)

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, heightDp = 760)
@Composable
private fun VistaHistorial() = TemaBalooTV {
    ContenidoHistorial(EJEMPLO, FiltroIdeas.Todo, "", emptyMap(), {}, {}, {}, {}, { _, _ -> }, {}, {}, {}, {})
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, heightDp = 760)
@Composable
private fun VistaHistorialCargando() = TemaBalooTV {
    ContenidoHistorial(EstadoHistorial.Cargando, FiltroIdeas.Todo, "", emptyMap(), {}, {}, {}, {}, { _, _ -> }, {}, {}, {}, {})
}
