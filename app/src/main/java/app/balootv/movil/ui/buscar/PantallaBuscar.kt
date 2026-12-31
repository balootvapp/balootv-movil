package app.balootv.movil.ui.buscar

import app.balootv.cerebro.textos.Frases
import app.balootv.movil.ui.componentes.LocalEnTuLista
import app.balootv.movil.ui.componentes.LocalVistos
import app.balootv.movil.ui.componentes.PantallaConMarco
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.balootv.movil.dominio.Ids
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.ui.Ruta
import app.balootv.movil.ui.componentes.Campo
import app.balootv.movil.ui.componentes.Cartel
import app.balootv.movil.ui.lista.descripcionCartel
import app.balootv.movil.carteles.conTamanoDeCartel
import app.balootv.movil.carteles.paraCartel
import app.balootv.movil.ui.tema.Ancho
import app.balootv.movil.ui.tema.LocalDiseno
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.ui.unit.Dp
import app.balootv.movil.ui.componentes.plataformaDelCartel
import app.balootv.movil.ui.componentes.urlLogo
import app.balootv.movil.ui.componentes.Esqueleto
import app.balootv.movil.ui.componentes.Iconos
import app.balootv.movil.ui.componentes.Vacio
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.TemaBalooTV

/** Margen de los lados, como el lienzo (18 px). */
private val Lado = 18.dp

private val VACIO: String get() = Frases.buscar.vacio

/**
 * La pestaña Buscar: el campo con el teclado abierto al entrar y los resultados de TMDB (su cartel, con el tipo y el año debajo).
 * Tocar uno abre su ficha ([onFicha]); al volver siguen los resultados. No hace falta Trakt.
 */
@Composable
fun PantallaBuscar(
    onFicha: (Ruta.Ficha) -> Unit,
    viewModel: BuscarViewModel = hiltViewModel(),
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val texto by viewModel.texto.collectAsStateWithLifecycle()
    ContenidoBuscar(estado, texto, onFicha, onBuscar = viewModel::buscar, onReintentar = viewModel::reintentar)
}

@Composable
private fun ContenidoBuscar(
    estado: EstadoBuscar,
    texto: String,
    onFicha: (Ruta.Ficha) -> Unit,
    onBuscar: (String) -> Unit,
    onReintentar: () -> Unit,
) {
    val foco = LocalFocusManager.current
    PantallaConMarco(titulo = Frases.navegacion.buscar, grande = true) { margen ->
        Column(Modifier.fillMaxSize()) {
            CampoBusqueda(texto, onBuscar, onListo = { foco.clearFocus() }, Modifier.padding(top = margen.calculateTopPadding()))
            Box(Modifier.weight(1f).imePadding()) {
                when (estado) {
                    // Sin nada escrito, solo buscar: el catálogo tiene su pestaña.
                    EstadoBuscar.Inicial -> VacioDesplazable(margen, VACIO)
                    is EstadoBuscar.Buscando -> Esqueletos(margen)
                    is EstadoBuscar.SinResultados ->
                        VacioDesplazable(margen, Frases.buscar.sinResultadosPrueba(estado.texto))
                    is EstadoBuscar.Error -> VacioDesplazable(margen, estado.mensaje, Frases.cuentas.reintentar, onReintentar)
                    is EstadoBuscar.Resultados -> Resultados(margen, estado.titulos) { titulo ->
                        foco.clearFocus()
                        titulo.ids.tmdb?.let { onFicha(Ruta.Ficha(titulo.tipo.tmdb, it)) }
                    }
                }
            }
        }
    }
}

/**
 * El campo con la lupa; al entrar en la pestaña sin nada buscado toma el foco y abre el teclado. Al volver de una
 * ficha con los resultados, no: taparía la lista.
 */
@Composable
private fun CampoBusqueda(texto: String, onBuscar: (String) -> Unit, onListo: () -> Unit, modifier: Modifier = Modifier) {
    val pedirFoco = remember { FocusRequester() }
    val teclado = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        if (texto.isNotEmpty()) return@LaunchedEffect
        pedirFoco.requestFocus()
        teclado?.show()
    }
    Campo(
        texto, onBuscar, Frases.buscar.peliculaOSerie,
        modifier = modifier.padding(horizontal = Lado, vertical = 8.dp).focusRequester(pedirFoco),
        icono = Iconos.Buscar,
        imeAction = ImeAction.Search,
        capitalizacion = KeyboardCapitalization.Sentences,
        onListo = onListo,
        onLimpiar = {
            onBuscar("")
            // Para escribir otra cosa al momento.
            pedirFoco.requestFocus()
            teclado?.show()
        },
    )
}

/** Como los carteles del Catálogo: crecen con la ventana y con «Tamaño de los carteles». */
@Composable
private fun anchoCartel(): Dp = when (LocalDiseno.current.ancho) {
    Ancho.COMPACTO -> 104.dp
    Ancho.MEDIO -> 120.dp
    Ancho.EXPANDIDO -> 136.dp
}.conTamanoDeCartel()

private const val PARTE_DEL_ANCHO = 0.9f

/** La rejilla de los resultados y la de sus esqueletos, con las mismas medidas: al llegar, nada salta. */
@Composable
private fun Rejilla(margen: PaddingValues, desplazable: Boolean = true, contenido: LazyGridScope.() -> Unit) {
    LazyVerticalGrid(
        // Algo menos que en las filas del Catálogo: en un móvil de 360 dp caben así tres por fila y no dos enormes.
        GridCells.Adaptive(anchoCartel() * PARTE_DEL_ANCHO), Modifier.fillMaxSize(), userScrollEnabled = desplazable,
        contentPadding = PaddingValues(start = Lado, end = Lado, top = 8.dp, bottom = margen.calculateBottomPadding() + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = contenido,
    )
}

/**
 * Los resultados, en carteles como los del Catálogo: con el estilo elegido en Ajustes › Catálogo › «Carteles» y sin
 * pasar antes por el cartel de siempre (cada uno deja su hueco y sale ya compuesto). Debajo, «Serie · 2025».
 */
@Composable
private fun Resultados(margen: PaddingValues, titulos: List<Titulo>, onElegir: (Titulo) -> Unit) {
    Rejilla(margen) {
        items(titulos, key = { it.clave }) { titulo -> Resultado(titulo) { onElegir(titulo) } }
    }
}

@Composable
private fun Resultado(titulo: Titulo, onClick: () -> Unit) {
    val pie = tipoYAnio(titulo)
    Cartel(
        url = titulo.cartel,
        titulo = titulo.titulo,
        logoPlataforma = plataformaDelCartel(titulo)?.let(::urlLogo),
        pie = pie,
        // La celda manda: el cartel ocupa su ancho.
        ancho = Dp.Unspecified,
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        descripcion = descripcionCartel(titulo, pie),
        enLista = titulo.clave in LocalEnTuLista.current,
        vista = titulo.clave in LocalVistos.current,
        para = remember(titulo) { titulo.paraCartel() },
    )
}

/** Los esqueletos ocupan lo mismo que los carteles de los resultados. */
@Composable
private fun Esqueletos(margen: PaddingValues) {
    val chip = RoundedCornerShape(Formas.Marca)
    Rejilla(margen, desplazable = false) {
        items(18) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Esqueleto(RoundedCornerShape(Formas.Pequeno), Modifier.fillMaxWidth().aspectRatio(2f / 3f))
                Esqueleto(chip, Modifier.fillMaxWidth(0.7f).height(14.dp))
            }
        }
    }
}

/**
 * El vacío de Baloo dentro de algo que se desplaza: con la letra al 200 % no se corta. Con el teclado abierto, la
 * frase sola y arriba, justo bajo el campo: en el hueco que deja el teclado no caben Baloo y la frase.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VacioDesplazable(margen: PaddingValues, texto: String, accion: String? = null, onAccion: (() -> Unit)? = null) {
    if (WindowInsets.isImeVisible) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Vacio(texto, accion, onAccion, dibujo = false)
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val alto = maxHeight
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(
                // Arriba no: el campo ya va debajo de la barra. Con el margen de arriba otra vez, con el teclado abierto
                // el texto quedaba fuera de la vista.
                Modifier.fillMaxWidth().heightIn(min = alto).padding(bottom = margen.calculateBottomPadding()),
                contentAlignment = Alignment.Center,
            ) {
                Vacio(texto, accion, onAccion)
            }
        }
    }
}

private val EJEMPLOS = listOf(
    Titulo(Tipo.PELICULA, Ids(1), "Pensión Albatros", anio = 2026),
    Titulo(Tipo.SERIE, Ids(11), "Pensión Albatros", "Albatross Guesthouse", 2025),
    Titulo(Tipo.SERIE, Ids(2), "Pensiones", anio = 2019),
)

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, heightDp = 780)
@Composable
private fun VistaBuscar() = TemaBalooTV {
    ContenidoBuscar(EstadoBuscar.Resultados("pensión", EJEMPLOS), "pensión", {}, {}, {})
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, heightDp = 780)
@Composable
private fun VistaBuscarBuscando() = TemaBalooTV {
    ContenidoBuscar(EstadoBuscar.Buscando("pensión"), "pensión", {}, {}, {})
}
