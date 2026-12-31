package app.balootv.movil.ui.catalogo

import app.balootv.cerebro.textos.Frases
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.EnTuLista
import app.balootv.movil.ui.componentes.LocalEnTuLista
import app.balootv.movil.ui.componentes.LocalVistos
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.balootv.cerebro.catalogo.ConfigCatalogo
import app.balootv.cerebro.catalogo.Plataforma
import app.balootv.cerebro.catalogo.Portada
import app.balootv.cerebro.catalogo.TipoFila
import app.balootv.cerebro.catalogo.Titulo
import app.balootv.cerebro.catalogo.TituloEnFila
import app.balootv.movil.ui.Ruta
import app.balootv.movil.ui.componentes.Cartel
import app.balootv.movil.carteles.conTamanoDeCartel
import app.balootv.cerebro.carteles.TituloCartel
import app.balootv.movil.ui.componentes.ChipFiltro
import app.balootv.movil.ui.componentes.Esqueleto
import app.balootv.movil.ui.componentes.PantallaConMarco
import app.balootv.movil.ui.componentes.Vacio
import app.balootv.movil.ui.componentes.plataformaDelCartel
import app.balootv.movil.ui.componentes.urlLogo
import app.balootv.movil.ui.tema.Ancho
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.LocalDiseno
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Texto

/** Margen de los lados, como el lienzo (18 px). */
private val Lado = 18.dp

private const val IMAGENES = "https://image.tmdb.org/t/p"

/** El cartel crece con la ventana: en la tablet caben carteles mayores sin que la fila se quede corta. */
@Composable
private fun anchoCartel(): Dp = when (LocalDiseno.current.ancho) {
    Ancho.COMPACTO -> 104.dp
    Ancho.MEDIO -> 120.dp
    Ancho.EXPANDIDO -> 136.dp
}.conTamanoDeCartel()

/**
 * La pestaña Catálogo, como Películas, Series y Anime de la tele y de Windows: arriba se elige el apartado y, en
 * Películas y Series, una plataforma (o todas); debajo, las filas (cada cartel lleva el logo de su plataforma, si está en una).
 * Tocar un cartel abre su ficha. No hace falta Trakt.
 */
@Composable
fun PantallaCatalogo(onFicha: (Ruta.Ficha) -> Unit, viewModel: CatalogoViewModel = hiltViewModel()) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    ContenidoCatalogo(
        estado, viewModel.plataformas, onFicha,
        onPortada = viewModel::elegirPortada, onPlataforma = viewModel::elegirPlataforma,
        onMas = viewModel::mas, onReintentar = viewModel::reintentar, onBajar = viewModel::haMovido,
    )
}

@Composable
internal fun ContenidoCatalogo(
    estado: EstadoCatalogo,
    plataformas: List<Plataforma>,
    onFicha: (Ruta.Ficha) -> Unit,
    onPortada: (Portada) -> Unit,
    onPlataforma: (Plataforma?) -> Unit,
    onMas: (String) -> Unit,
    onReintentar: () -> Unit,
    onBajar: () -> Unit = {},
) {
    // Si la persona baja por las filas, lo que ve ya no se cambia debajo («Ocultar lo ya visto» al arrancar).
    val lista = rememberLazyListState()
    LaunchedEffect(lista) {
        snapshotFlow { lista.firstVisibleItemIndex > 0 || lista.firstVisibleItemScrollOffset > 0 }.first { it }
        onBajar()
    }
    PantallaConMarco(titulo = Frases.navegacion.catalogo, grande = true) { margen ->
        Column(Modifier.fillMaxSize()) {
            // El apartado y la plataforma quedan a mano mientras se recorren las filas.
            Selector(estado, plataformas, onPortada, onPlataforma, Modifier.padding(top = margen.calculateTopPadding()))
            if (estado.fallo) {
                VacioDesplazable(
                    margen, Frases.catalogo.sinCargar, Frases.cuentas.reintentar, onReintentar,
                )
                return@Column
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                state = lista,
                contentPadding = PaddingValues(top = 8.dp, bottom = margen.calculateBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                items(estado.filas.filter { it.cargando || it.titulos.isNotEmpty() }, key = { it.id }) { fila ->
                    Fila(fila, onFicha, onMas)
                }
            }
        }
    }
}

/** «Películas · Series · Anime» y, debajo, «Todas · Netflix · Prime Video…» (no en Anime: va sin plataformas). */
@Composable
private fun Selector(
    estado: EstadoCatalogo,
    plataformas: List<Plataforma>,
    onPortada: (Portada) -> Unit,
    onPlataforma: (Plataforma?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Lado), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Portada.entries.forEach { p -> ChipFiltro(nombre(p), elegido = estado.portada == p, onClick = { onPortada(p) }) }
        }
        if (estado.ofreceFiltro) {
            LazyRow(contentPadding = PaddingValues(horizontal = Lado), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "todas") { ChipFiltro(Frases.navegacion.todasLasPlataformas, elegido = estado.plataforma == null, onClick = { onPlataforma(null) }) }
                items(plataformas, key = { it.id }) { p -> ChipFiltro(p.nombre, elegido = estado.plataforma == p, onClick = { onPlataforma(p) }) }
            }
        }
    }
}

@Composable
private fun Fila(fila: FilaCatalogo, onFicha: (Ruta.Ficha) -> Unit, onMas: (String) -> Unit) {
    val ancho = anchoCartel()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Texto(fila.titulo, estilo = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = Lado).semantics { heading() })
        if (fila.titulos.isEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState(), enabled = false).padding(horizontal = Lado), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(6) { Esqueleto(RoundedCornerShape(Formas.Pequeno), Modifier.width(ancho).aspectRatio(2f / 3f)) }
            }
            return@Column
        }
        LazyRow(contentPadding = PaddingValues(horizontal = Lado), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(fila.titulos, key = { _, t -> t.titulo.tmdbId }) { i, t ->
                // Cerca del final se pide la página siguiente. Si falla, se vuelve a pedir al volver a acercarse.
                if (i >= fila.titulos.size - 6) LaunchedEffect(fila.titulos.size) { onMas(fila.id) }
                CartelCatalogo(t, ancho, onFicha)
            }
        }
    }
}

@Composable
private fun CartelCatalogo(e: TituloEnFila, ancho: Dp, onFicha: (Ruta.Ficha) -> Unit) {
    val t = e.titulo
    val anio = t.fecha?.take(4)
    val plataforma = plataformaDelCartel(t.tipo, t.tmdbId, elegida = e.plataforma)
    Cartel(
        url = t.poster?.let { "$IMAGENES/w342$it" },
        titulo = t.nombre,
        logoPlataforma = plataforma?.let(::urlLogo),
        pie = null,
        ancho = ancho,
        onClick = { onFicha(Ruta.Ficha(if (t.tipo == TipoFila.SERIE) "tv" else "movie", t.tmdbId)) },
        descripcion = listOfNotNull(t.nombre, anio, plataforma?.nombre).joinToString(", "),
        enLista = EnTuLista.clave(if (t.tipo == TipoFila.SERIE) Tipo.SERIE else Tipo.PELICULA, t.tmdbId) in LocalEnTuLista.current,
        vista = EnTuLista.clave(if (t.tipo == TipoFila.SERIE) Tipo.SERIE else Tipo.PELICULA, t.tmdbId) in LocalVistos.current,
        para = remember(t.tipo, t.tmdbId) { TituloCartel.de(t.tipo, t.tmdbId) },
    )
}

/** El vacío de Baloo dentro de algo que se desplaza: con la letra al 200 % no se corta. */
@Composable
private fun VacioDesplazable(margen: PaddingValues, texto: String, accion: String? = null, onAccion: (() -> Unit)? = null) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val alto = maxHeight
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(
                Modifier.fillMaxWidth().heightIn(min = alto).padding(bottom = margen.calculateBottomPadding()),
                contentAlignment = Alignment.Center,
            ) {
                Vacio(texto, accion, onAccion)
            }
        }
    }
}

internal fun nombre(p: Portada): String = when (p) {
    Portada.PELICULAS -> Frases.catalogo.peliculas
    Portada.SERIES -> Frases.catalogo.series
    Portada.ANIME -> Frases.catalogo.anime
}

private val EJEMPLO = EstadoCatalogo(
    filas = listOf(
        FilaCatalogo(
            "estrenos-peliculas",
            (1..6).map {
                TituloEnFila(
                    Titulo(it, TipoFila.PELICULA, "Película $it", null, null, null, "2026-01-01", 7.5, 100, 1.0, emptyList(), "es"),
                    ConfigCatalogo.plataformas[it % 3],
                )
            },
            cargando = false,
        ),
        FilaCatalogo("cine-espanol"),
    ),
)

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, heightDp = 760)
@Composable
private fun VistaCatalogo() = TemaBalooTV {
    ContenidoCatalogo(EJEMPLO, ConfigCatalogo.plataformas, {}, {}, {}, {}, {})
}
