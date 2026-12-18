package app.balootv.movil.ui.buscar

import app.balootv.movil.ui.componentes.LocalEnTuLista
import app.balootv.movil.ui.componentes.LocalVistos
import app.balootv.movil.ui.componentes.PantallaConMarco
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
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
import app.balootv.movil.ui.componentes.plataformaDelCartel
import app.balootv.movil.ui.componentes.urlLogo
import app.balootv.movil.ui.componentes.Esqueleto
import app.balootv.movil.ui.componentes.Iconos
import app.balootv.movil.ui.componentes.Vacio
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Texto

/** Margen de los lados, como el lienzo (18 px). */
private val Lado = 18.dp

private val AnchoResultado = 62.dp

private const val VACIO = "Busca una película o una serie para verla, descargarla o apuntarla."

/**
 * La pestaña Buscar: el campo con el teclado abierto al entrar y los resultados de TMDB (cartel, título, tipo y año).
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
    PantallaConMarco(titulo = "Buscar", grande = true) { margen ->
        Column(Modifier.fillMaxSize()) {
            CampoBusqueda(texto, onBuscar, onListo = { foco.clearFocus() }, Modifier.padding(top = margen.calculateTopPadding()))
            Box(Modifier.weight(1f).imePadding()) {
                when (estado) {
                    // Sin nada escrito, solo buscar: el catálogo tiene su pestaña.
                    EstadoBuscar.Inicial -> VacioDesplazable(margen, VACIO)
                    is EstadoBuscar.Buscando -> Esqueletos(margen)
                    is EstadoBuscar.SinResultados ->
                        VacioDesplazable(margen, "No encuentro nada con «${estado.texto}». Prueba con el título original.")
                    is EstadoBuscar.Error -> VacioDesplazable(margen, estado.mensaje, "Reintentar", onReintentar)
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
        texto, onBuscar, "Película o serie",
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

/** En una pantalla ancha (la tablet, el móvil en horizontal), los resultados van en columnas de este ancho mínimo. */
private val AnchoColumna = 340.dp

@Composable
private fun Resultados(margen: PaddingValues, titulos: List<Titulo>, onElegir: (Titulo) -> Unit) {
    LazyVerticalGrid(
        GridCells.Adaptive(AnchoColumna), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = margen.calculateBottomPadding()),
    ) {
        items(titulos, key = { it.clave }) { titulo -> Fila(titulo) { onElegir(titulo) } }
    }
}

/** Un resultado: cartel de 62 dp, título y «Serie · 2025». */
@Composable
private fun Fila(titulo: Titulo, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = Lado, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Cartel(titulo.cartel, titulo.titulo, plataformaDelCartel(titulo)?.let(::urlLogo), null, ancho = AnchoResultado, descripcion = null,
            enLista = titulo.clave in LocalEnTuLista.current, vista = titulo.clave in LocalVistos.current)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Texto(titulo.titulo, estilo = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Texto(tipoYAnio(titulo), color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Los esqueletos ocupan lo mismo que las filas de resultados: al llegar, nada salta. */
@Composable
private fun Esqueletos(margen: PaddingValues) {
    val chip = RoundedCornerShape(Formas.Marca)
    LazyVerticalGrid(
        GridCells.Adaptive(AnchoColumna), Modifier.fillMaxSize(), userScrollEnabled = false,
        contentPadding = PaddingValues(bottom = margen.calculateBottomPadding()),
    ) {
        items(18) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Lado, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Esqueleto(RoundedCornerShape(Formas.Pequeno), Modifier.width(AnchoResultado).aspectRatio(2f / 3f))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Esqueleto(chip, Modifier.fillMaxWidth(0.6f).height(18.dp))
                    Esqueleto(chip, Modifier.fillMaxWidth(0.35f).height(14.dp))
                }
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
