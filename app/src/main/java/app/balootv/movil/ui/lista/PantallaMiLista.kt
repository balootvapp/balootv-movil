package app.balootv.movil.ui.lista

import app.balootv.cerebro.textos.Frases
import app.balootv.movil.ui.componentes.rememberRetenido
import app.balootv.movil.ui.componentes.PantallaConMarco
import app.balootv.movil.ui.componentes.translucido
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.balootv.movil.dominio.AccionTitulo
import app.balootv.movil.dominio.Apuntado
import app.balootv.movil.dominio.EstadoApuntado
import app.balootv.movil.dominio.Ids
import app.balootv.movil.dominio.ListaPersonal
import app.balootv.movil.dominio.Plataformas
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.dominio.Visto
import app.balootv.movil.ui.Ruta
import app.balootv.movil.ui.componentes.AccionesTituloViewModel
import app.balootv.movil.ui.componentes.ArribaSiEntraUnAviso
import app.balootv.movil.ui.componentes.BotonPrincipal
import app.balootv.movil.ui.componentes.BotonSecundario
import app.balootv.movil.ui.componentes.BotonesAcciones
import app.balootv.movil.ui.componentes.Cartel
import app.balootv.movil.carteles.conTamanoDeCartel
import app.balootv.movil.carteles.paraCartel
import app.balootv.movil.ui.componentes.plataformaDelCartel
import app.balootv.movil.ui.componentes.urlLogo
import app.balootv.movil.ui.componentes.Esqueleto
import app.balootv.movil.ui.componentes.Hoja
import app.balootv.movil.ui.componentes.Imagen
import app.balootv.movil.ui.componentes.Vacio
import app.balootv.movil.ui.inicio.bandaSinConexion
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Texto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.time.Instant

/** Margen de los lados, como el lienzo (18 px). */
private val Lado = 18.dp

private val AnchoCartel = 96.dp
private val AnchoVista = 66.dp
private val AnchoCandidato = 62.dp

/** El título de la hoja de la pulsación larga y si aún no ha subido. */
private data class Elegido(val titulo: Titulo, val sinSubir: Boolean = false)

/**
 * Mi lista: Pendientes (la lista de seguimiento de Trakt, la misma que la tele), Vistas hace
 * poco y, debajo, una fila por cada lista propia de Trakt con su nombre (solo se leen: sin hoja de acciones). Tocar un cartel con TMDB abre la ficha; la pulsación larga, la hoja con
 * las acciones de cualquier título (`AccionesTitulo`) y «Quitar de Mi lista». Con Trakt, arriba a la derecha se abre el Historial. [onHoja] dice si la hoja está abierta, para que la barra inferior se aparte.
 */
@Composable
fun PantallaMiLista(
    onAjustes: () -> Unit,
    onVincular: () -> Unit,
    onFicha: (Ruta.Ficha) -> Unit,
    onHoja: (Boolean) -> Unit,
    onHistorial: () -> Unit,
    viewModel: MiListaViewModel = hiltViewModel(),
    acciones: AccionesTituloViewModel = hiltViewModel(),
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val refrescando by viewModel.refrescando.collectAsStateWithLifecycle()
    // Al volver a la pestaña o a la app, lo apuntado y visto en la tele entretanto.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.alEntrar() }
    val conHistorial by viewModel.conHistorial.collectAsStateWithLifecycle()
    ContenidoMiLista(
        estado, refrescando, Instant.now(), onAjustes, onVincular, onFicha, onHoja,
        onRefrescar = viewModel::refrescar,
        opciones = acciones::opciones,
        onAccion = acciones::aplicar,
        onQuitar = viewModel::quitar,
        onReintentarBloqueadas = viewModel::reintentarBloqueadas,
        onHistorial = onHistorial.takeIf { conHistorial },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContenidoMiLista(
    estado: EstadoLista,
    refrescando: Boolean,
    ahora: Instant,
    onAjustes: () -> Unit,
    onVincular: () -> Unit,
    onFicha: (Ruta.Ficha) -> Unit,
    onHoja: (Boolean) -> Unit,
    onRefrescar: () -> Unit,
    opciones: (Titulo) -> Flow<List<AccionTitulo>>,
    onAccion: (Titulo, AccionTitulo) -> Unit,
    onQuitar: (Titulo) -> Unit,
    onReintentarBloqueadas: () -> Unit,
    onHistorial: (() -> Unit)? = null,
) {
    var elegido by rememberRetenido<Elegido?>(null)
    val conHoja = elegido != null
    LaunchedEffect(conHoja) { onHoja(conHoja) }
    DisposableEffect(Unit) { onDispose { onHoja(false) } }
    PantallaConMarco(
        titulo = Frases.ficha.miLista,
        grande = true,
        acciones = {
            onHistorial?.let {
                TextButton(onClick = it) { Texto(Frases.historial.historial, color = LocalContentColor.current, estilo = MaterialTheme.typography.labelLarge) }
            }
        },
    ) { margen ->
        // Con la hoja abierta, TalkBack no recorre lo de debajo.
        Box(Modifier.fillMaxSize().then(if (conHoja) Modifier.clearAndSetSemantics {} else Modifier)) {
            when (estado) {
                EstadoLista.SinTrakt ->
                    VacioDesplazable(margen, Frases.miLista.vinculaEnAjustes, Frases.navegacion.irAAjustes, onVincular)
                EstadoLista.SesionCaducada ->
                    VacioDesplazable(margen, Frases.cuentas.sesionDeTuCuentaCerrada, Frases.ajustes.vincular, onVincular)
                else -> {
                    val tirar = rememberPullToRefreshState()
                    val girando = refrescando && estado !is EstadoLista.Cargando
                    PullToRefreshBox(
                        isRefreshing = girando,
                        onRefresh = onRefrescar,
                        state = tirar,
                        modifier = Modifier.fillMaxSize(),
                        indicator = {
                            PullToRefreshDefaults.Indicator(
                                state = tirar,
                                isRefreshing = girando,
                                modifier = Modifier.align(Alignment.TopCenter).padding(top = margen.calculateTopPadding()),
                            )
                        },
                    ) {
                        when (estado) {
                            EstadoLista.Cargando -> Esqueletos(margen)
                            EstadoLista.Vacio ->
                                VacioDesplazable(margen, Frases.miLista.nadaApuntado)
                            is EstadoLista.Error -> VacioDesplazable(margen, estado.mensaje, Frases.cuentas.reintentar, onRefrescar)
                            is EstadoLista.Datos -> Filas(margen, estado, ahora, onFicha, onReintentarBloqueadas) { elegido = it }
                            else -> Unit
                        }
                    }
                }
            }
        }
        val abierto = elegido
        Hoja(visible = abierto != null, onCerrar = { elegido = null }) {
            // Mientras baja al cerrarse, la hoja sigue enseñando lo último elegido.
            var ultimo by remember { mutableStateOf<Elegido?>(null) }
            if (abierto != null) ultimo = abierto
            ultimo?.let { contenido ->
                // Al cerrarse, las opciones de antes de tocar: no cambian mientras baja.
                val vivas by remember(contenido.titulo.clave) { opciones(contenido.titulo) }.collectAsStateWithLifecycle(emptyList())
                var mostradas by remember(contenido.titulo.clave) { mutableStateOf(vivas) }
                if (abierto != null) mostradas = vivas
                ContenidoHoja(
                    contenido, mostradas,
                    onFicha = contenido.titulo.ficha()?.let { f -> { elegido = null; onFicha(f) } },
                    onAccion = { onAccion(contenido.titulo, it); elegido = null },
                    onQuitar = { onQuitar(contenido.titulo); elegido = null },
                )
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
            Box(
                Modifier.fillMaxWidth().heightIn(min = alto).padding(margen),
                contentAlignment = Alignment.Center,
            ) {
                Vacio(texto, accion, onAccion)
            }
        }
    }
}

private fun Titulo.ficha(): Ruta.Ficha? = ids.tmdb?.let { Ruta.Ficha(tipo.tmdb, it) }

@Composable
private fun Filas(
    margen: PaddingValues,
    datos: EstadoLista.Datos,
    ahora: Instant,
    onFicha: (Ruta.Ficha) -> Unit,
    onReintentarBloqueadas: () -> Unit,
    onElegir: (Elegido) -> Unit,
) {
    val bandas = bandasDeLista(datos.aviso?.texto, datos.bloqueadasPorLimite, datos.servicio)
    val columna = rememberLazyListState()
    // Como en Inicio: un aviso que entra el primero no se queda escondido debajo de la cabecera.
    ArribaSiEntraUnAviso(columna, bandas.size + if (datos.sinConexionDesde != null) 1 else 0)
    LazyColumn(
        Modifier.fillMaxSize(),
        state = columna,
        contentPadding = PaddingValues(top = margen.calculateTopPadding() + 8.dp, bottom = margen.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        if (datos.sinConexionDesde != null) {
            item(key = "sinconexion") { Banda(bandaSinConexion(datos.sinConexionDesde, ahora)) }
        }
        bandas.forEach { banda ->
            item(key = banda.clave) {
                if (banda.reintentar) Banda(banda.texto, Frases.cuentas.reintentar, onReintentarBloqueadas) else Banda(banda.texto)
            }
        }
        if (datos.pendientes.isNotEmpty()) {
            item(key = "pendientes") {
                // Lo recién apuntado entra el primero: si la fila estaba al principio, se queda al principio para que
                // se vea (con claves, la fila se anclaba en el que ya estaba y el nuevo quedaba escondido a la izquierda).
                val fila = rememberLazyListState()
                val primera = datos.pendientes.first().titulo.clave
                LaunchedEffect(primera) { if (!fila.isScrollInProgress && fila.firstVisibleItemIndex <= 1) fila.scrollToItem(0) }
                Seccion(Frases.cuentas.simklPendientes, datos.pendientes.size) {
                    LazyRow(state = fila, contentPadding = PaddingValues(horizontal = Lado), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(datos.pendientes, key = { it.titulo.clave }) { fila ->
                            CartelDeLista(fila.titulo, fila.sinSubir, AnchoCartel.conTamanoDeCartel(), onFicha) {
                                onElegir(Elegido(fila.titulo, fila.sinSubir))
                            }
                        }
                    }
                }
            }
        }
        if (datos.vistasHacePoco.isNotEmpty()) {
            item(key = "vistas") {
                Seccion(Frases.miLista.vistasHacePoco) {
                    LazyRow(contentPadding = PaddingValues(horizontal = Lado), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(datos.vistasHacePoco, key = { it.titulo.clave }) { visto ->
                            CartelDeLista(visto.titulo, false, AnchoVista, onFicha, onLargo = null)
                        }
                    }
                }
            }
        }
        datos.listas.forEach { lista ->
            item(key = "lista-${lista.id}") {
                Seccion(lista.nombre, lista.titulos.size) {
                    LazyRow(contentPadding = PaddingValues(horizontal = Lado), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(lista.titulos, key = { it.clave }) { titulo ->
                            CartelDeLista(titulo, false, AnchoCartel.conTamanoDeCartel(), onFicha, onLargo = null)
                        }
                    }
                }
            }
        }
    }
}

/** Un cartel de Mi lista: con TMDB abre la ficha al tocarlo; [onLargo], la hoja (sin TMDB, solo la hoja). */
@Composable
private fun CartelDeLista(
    titulo: Titulo,
    sinSubir: Boolean,
    ancho: Dp,
    onFicha: (Ruta.Ficha) -> Unit,
    onLargo: (() -> Unit)?,
) {
    val ficha = titulo.ficha()
    Cartel(
        url = titulo.cartel,
        titulo = titulo.titulo,
        logoPlataforma = plataformaDelCartel(titulo)?.let(::urlLogo),
        pie = null,
        ancho = ancho,
        onClick = if (ficha != null) ({ onFicha(ficha) }) else onLargo,
        onLongClick = onLargo,
        descripcion = descripcionCartel(titulo, null, sinSubir),
        sinSubir = sinSubir,
        // Sin TMDB, tocarlo abre la hoja, no la ficha.
        accion = if (ficha != null) Frases.navegacion.abrirLaFicha else Frases.navegacion.masAcciones,
        para = remember(titulo) { titulo.paraCartel() },
    )
}

/**
 * La hoja de la pulsación larga: el candidato, «Abrir la ficha» (donde se reproduce y se descarga), las
 * acciones de cualquier título y «Quitar de Mi lista» (la de las acciones sobraría: es la misma).
 */
@Composable
private fun ContenidoHoja(
    elegido: Elegido,
    opciones: List<AccionTitulo>,
    onFicha: (() -> Unit)?,
    onAccion: (AccionTitulo) -> Unit,
    onQuitar: () -> Unit,
) {
    val titulo = elegido.titulo
    // Con la letra al 200 % y una sinopsis larga no cabe: la [Hoja] se desplaza por dentro (aquí no, que dos anidados cierran la app).
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Cartel(titulo.cartel, titulo.titulo, null, null, ancho = AnchoCandidato, descripcion = null)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Texto(titulo.titulo, estilo = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Texto(metaTitulo(titulo), color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
                val plataforma = plataformaDelCartel(titulo)
                if (plataforma != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Imagen(urlLogo(plataforma), null, Modifier.size(16.dp).clip(RoundedCornerShape(Formas.Marca)))
                        Texto(plataforma.nombre, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, maxLines = 1)
                    }
                }
                if (elegido.sinSubir) Texto(Frases.miLista.aunNoHaSubido, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
            }
        }
        // El episodio que toca llega un momento después: encima del todo, para no mover «Abrir la ficha» bajo el dedo.
        val (deEpisodio, demas) = opciones.partition { it is AccionTitulo.MarcarQueToca }
        if (deEpisodio.isNotEmpty()) BotonesAcciones(deEpisodio, onAccion)
        if (onFicha != null) BotonPrincipal(Frases.navegacion.abrirLaFicha, onClick = onFicha, modifier = Modifier.fillMaxWidth())
        BotonesAcciones(demas.filterNot { it == AccionTitulo.QuitarDeMiLista }, onAccion)
        BotonSecundario(Frases.acciones.quitarDeMiLista, onQuitar, Modifier.fillMaxWidth())
    }
}

/** «Sin conexión · actualizado hace 2 h», una causa o el límite de Trakt, sin color; con [accion], tocable. */
@Composable
private fun Banda(texto: String, accion: String? = null, onAccion: (() -> Unit)? = null) {
    Row(
        Modifier.padding(horizontal = Lado).fillMaxWidth()
            .clip(RoundedCornerShape(Formas.Pequeno))
            .translucido(RoundedCornerShape(Formas.Pequeno), conTexto = true)
            .then(if (onAccion != null) Modifier.clickable(role = Role.Button, onClick = onAccion) else Modifier)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Texto(texto, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (accion != null) Texto(accion, color = Colores.Texto, estilo = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

/** «Pendientes 14»: el título y, en gris, cuántos hay. */
@Composable
private fun Seccion(titulo: String, cuantos: Int? = null, contenido: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FlowRow(Modifier.padding(horizontal = Lado), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Texto(titulo, estilo = MaterialTheme.typography.titleMedium)
            if (cuantos != null) Texto(cuantos.toString(), color = Colores.Texto3, estilo = MaterialTheme.typography.titleMedium)
        }
        contenido()
    }
}

/** Los esqueletos ocupan lo mismo que las tres filas con datos, con sus títulos: al llegar, nada salta. */
@Composable
private fun Esqueletos(margen: PaddingValues) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = margen.calculateTopPadding() + 8.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        listOf(Frases.cuentas.simklPendientes to AnchoCartel.conTamanoDeCartel(), Frases.miLista.vistasHacePoco to AnchoVista).forEach { (titulo, ancho) ->
            Seccion(titulo) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState(), enabled = false).padding(horizontal = Lado),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    repeat(5) { Esqueleto(RoundedCornerShape(Formas.Pequeno), Modifier.width(ancho).aspectRatio(2f / 3f)) }
                }
            }
        }
        Spacer(Modifier.height(margen.calculateBottomPadding()))
    }
}

private val AHORA_EJEMPLO = Instant.parse("2026-10-25T10:00:00Z")
private val PENSION = Titulo(Tipo.SERIE, Ids(12), "Pensión Albatros", anio = 2025, episodios = 4, plataformas = listOf(Plataformas.porId(8)!!))
private val APUNTADA = Apuntado(1, Tipo.SERIE, 12, "Pensión Albatros", AHORA_EJEMPLO.minusSeconds(3 * 86_400), EstadoApuntado.PENDIENTE)
private val EJEMPLO = EstadoLista.Datos(
    pendientes = listOf(
        FilaPendiente(Titulo(Tipo.PELICULA, Ids(1), "Faro de invierno"), sinSubir = true),
        FilaPendiente(Titulo(Tipo.SERIE, Ids(2), "Guardia de noche")),
        FilaPendiente(Titulo(Tipo.SERIE, Ids(null, trakt = 3), "Brumas")),
        FilaPendiente(PENSION, APUNTADA, sinSubir = true),
    ),
    vistasHacePoco = listOf(Visto(Titulo(Tipo.SERIE, Ids(6), "El valle"), null, AHORA_EJEMPLO)),
    bloqueadasPorLimite = 1,
    sinConexionDesde = AHORA_EJEMPLO.minusSeconds(7_200),
    listas = listOf(
        ListaPersonal(9, "Para el finde", listOf(Titulo(Tipo.PELICULA, Ids(7), "Mar adentro"), Titulo(Tipo.SERIE, Ids(2), "Guardia de noche"))),
    ),
)

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, heightDp = 760)
@Composable
private fun VistaMiLista() = TemaBalooTV {
    ContenidoMiLista(EJEMPLO, false, AHORA_EJEMPLO, {}, {}, {}, {}, {}, { flowOf(emptyList()) }, { _, _ -> }, {}, {})
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, heightDp = 760)
@Composable
private fun VistaMiListaCargando() = TemaBalooTV {
    ContenidoMiLista(EstadoLista.Cargando, false, AHORA_EJEMPLO, {}, {}, {}, {}, {}, { flowOf(emptyList()) }, { _, _ -> }, {}, {})
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, heightDp = 480)
@Composable
private fun VistaHojaMiLista() = TemaBalooTV {
    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ContenidoHoja(Elegido(PENSION, sinSubir = true), listOf(AccionTitulo.MarcarSerie), {}, {}, {})
    }
}
