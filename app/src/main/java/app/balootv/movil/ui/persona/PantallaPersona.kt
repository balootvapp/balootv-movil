package app.balootv.movil.ui.persona

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.balootv.movil.dominio.Ids
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.ui.tema.Ancho
import app.balootv.movil.ui.tema.LocalDiseno
import app.balootv.movil.ui.Ruta
import app.balootv.movil.ui.componentes.Cartel
import app.balootv.movil.ui.componentes.Esqueleto
import app.balootv.movil.ui.componentes.LocalEnTuLista
import app.balootv.movil.ui.componentes.LocalVistos
import app.balootv.movil.ui.componentes.PantallaConMarco
import app.balootv.movil.ui.componentes.Vacio
import app.balootv.movil.carteles.conTamanoDeCartel
import app.balootv.movil.carteles.paraCartel
import app.balootv.movil.ui.lista.descripcionCartel
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.TemaBalooTV

/**
 * Las películas y series de una persona de «Dirección y reparto»: su nombre
 * arriba y sus carteles en rejilla, con las marcas de «visto» y «en tu lista». Sin biografía, retrato ni pestañas.
 * Tocar un cartel abre su ficha; «Volver», a la ficha de la que se vino.
 */
@Composable
fun PantallaPersona(
    nombre: String,
    onAtras: () -> Unit,
    onFicha: (Ruta.Ficha) -> Unit,
    viewModel: PersonaViewModel = hiltViewModel(),
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    ContenidoPersona(nombre, estado, onAtras, onFicha, viewModel::reintentar)
}

@Composable
internal fun ContenidoPersona(
    nombre: String,
    estado: EstadoPersona,
    onAtras: () -> Unit,
    onFicha: (Ruta.Ficha) -> Unit,
    onReintentar: () -> Unit,
) {
    PantallaConMarco(titulo = nombre, onAtras = onAtras) { margen ->
        when (estado) {
            EstadoPersona.Error -> Box(Modifier.padding(margen)) {
                Vacio("No se han podido cargar sus películas y series. Mira la conexión y vuelve a intentarlo.", "Reintentar", onReintentar)
            }
            is EstadoPersona.Datos -> if (estado.obras.isEmpty()) {
                Box(Modifier.padding(margen)) { Vacio("No hay películas ni series suyas que mostrar.") }
            } else {
                Rejilla(margen) {
                    items(estado.obras, key = { it.clave }) { titulo -> CartelPersona(titulo, onFicha) }
                }
            }
            EstadoPersona.Cargando -> Rejilla(margen, desplazable = false) {
                items(12) { Esqueleto(RoundedCornerShape(Formas.Pequeno), Modifier.fillMaxWidth().aspectRatio(2f / 3f)) }
            }
        }
    }
}

@Composable
private fun Rejilla(
    margen: PaddingValues,
    desplazable: Boolean = true,
    contenido: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(anchoCartel()),
        modifier = Modifier.fillMaxSize(),
        userScrollEnabled = desplazable,
        contentPadding = PaddingValues(
            start = Lado, end = Lado,
            top = margen.calculateTopPadding() + 8.dp,
            bottom = margen.calculateBottomPadding() + 24.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = contenido,
    )
}

@Composable
private fun CartelPersona(titulo: Titulo, onFicha: (Ruta.Ficha) -> Unit) {
    val tmdbId = titulo.ids.tmdb
    val pie = listOfNotNull(titulo.anio?.toString(), "Serie".takeIf { titulo.tipo == Tipo.SERIE }).joinToString(" · ").ifEmpty { null }
    Cartel(
        url = titulo.cartel,
        titulo = titulo.titulo,
        logoPlataforma = null,
        pie = pie,
        // La celda manda: el cartel ocupa su ancho.
        ancho = Dp.Unspecified,
        modifier = Modifier.fillMaxWidth(),
        onClick = tmdbId?.let { { onFicha(Ruta.Ficha(titulo.tipo.tmdb, it)) } },
        descripcion = descripcionCartel(titulo, pie),
        enLista = titulo.clave in LocalEnTuLista.current,
        vista = titulo.clave in LocalVistos.current,
        para = remember(titulo) { titulo.paraCartel() },
    )
}

/** Como los carteles del Catálogo: crecen con la ventana. */
@Composable
private fun anchoCartel(): Dp = when (LocalDiseno.current.ancho) {
    Ancho.COMPACTO -> 104.dp
    Ancho.MEDIO -> 120.dp
    Ancho.EXPANDIDO -> 136.dp
}.conTamanoDeCartel()

private val Lado = 18.dp

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, heightDp = 760)
@Composable
private fun VistaPersona() = TemaBalooTV {
    ContenidoPersona(
        "Lucía Ferrer",
        EstadoPersona.Datos((1..9).map { Titulo(if (it % 3 == 0) Tipo.SERIE else Tipo.PELICULA, Ids(it), "Título $it", anio = 2010 + it) }),
        {}, {}, {},
    )
}
