package app.balootv.movil.ui.ideas

import app.balootv.movil.ui.componentes.ChipFiltro
import app.balootv.movil.ui.componentes.PantallaConMarco
import app.balootv.movil.ui.componentes.translucido
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.balootv.movil.dominio.ClaseFila
import app.balootv.movil.dominio.FilaIdeas
import app.balootv.movil.dominio.FiltroIdeas
import app.balootv.movil.dominio.Ids
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.ui.Ruta
import app.balootv.movil.ui.componentes.Cartel
import app.balootv.movil.ui.componentes.ConHojaAcciones
import app.balootv.movil.ui.componentes.Esqueleto
import app.balootv.movil.ui.componentes.Vacio
import app.balootv.movil.ui.inicio.bandaSinConexion
import app.balootv.movil.ui.lista.descripcionCartel
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Texto
import java.time.Instant

/** Margen de los lados, como el lienzo (18 px). */
private val Lado = 18.dp

private val AnchoCartel = 96.dp

/**
 * Ideas para ver esta noche: el selector «Todo · Películas · Series» y filas horizontales de carteles («Para ti»,
 * «Porque viste…», lo de la semana y lo del mes). Tocar un cartel abre la ficha. Se pide a Trakt una vez al día, al
 * abrir la pestaña; no hay tirar hacia abajo porque el mismo día no traería nada nuevo. La pulsación larga en un
 * cartel abre la hoja de acciones; [onHoja] dice si está abierta.
 */
@Composable
fun PantallaIdeas(
    onAjustes: () -> Unit,
    onVincular: () -> Unit,
    onFicha: (Ruta.Ficha) -> Unit,
    onHoja: (Boolean) -> Unit,
    viewModel: IdeasViewModel = hiltViewModel(),
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val filtro by viewModel.filtro.collectAsStateWithLifecycle()
    val enLaTele by viewModel.temporadasEnLaTele.collectAsStateWithLifecycle()
    ConHojaAcciones(onHoja) { abrir ->
        ContenidoIdeas(estado, filtro, Instant.now(), onAjustes, onVincular, onFicha, abrir, viewModel::elegir, viewModel::refrescar, enLaTele)
    }
}

@Composable
private fun ContenidoIdeas(
    estado: EstadoIdeas,
    filtro: FiltroIdeas,
    ahora: Instant,
    onAjustes: () -> Unit,
    onVincular: () -> Unit,
    onFicha: (Ruta.Ficha) -> Unit,
    onMas: (Titulo) -> Unit,
    onFiltro: (FiltroIdeas) -> Unit,
    onReintentar: () -> Unit,
    temporadasEnLaTele: Map<String, Int> = emptyMap(),
) {
    PantallaConMarco(titulo = "Ideas", grande = true) { margen ->
        // Con los filtros debajo de la barra, la lista solo necesita el margen de abajo.
        val abajo = PaddingValues(bottom = margen.calculateBottomPadding())
        Column(Modifier.fillMaxSize()) {
            when (estado) {
                EstadoIdeas.SinTrakt ->
                    VacioDesplazable(margen, "Vincula Trakt en Ajustes para tener ideas de qué ver esta noche", "Ir a Ajustes", onAjustes)
                EstadoIdeas.SesionCaducada ->
                    VacioDesplazable(margen, "Trakt ha cerrado la sesión. Vuelve a vincular.", "Vincular", onVincular)
                else -> {
                    Box(Modifier.padding(top = margen.calculateTopPadding())) { Filtros(filtro, onFiltro) }
                    when (estado) {
                        EstadoIdeas.Cargando -> Esqueletos(abajo)
                        EstadoIdeas.Vacio -> VacioDesplazable(abajo, textoVacio(filtro))
                        is EstadoIdeas.Error -> VacioDesplazable(abajo, estado.mensaje, "Reintentar", onReintentar)
                        is EstadoIdeas.Datos -> Filas(abajo, estado, ahora, onFicha, onMas, temporadasEnLaTele)
                        else -> Unit
                    }
                }
            }
        }
    }
}

/** «Todo · Películas · Series»: píldoras de cristal, blanca la elegida. También en Historial. */
@Composable
internal fun Filtros(filtro: FiltroIdeas, onFiltro: (FiltroIdeas) -> Unit, margen: Dp = Lado) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = margen, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FiltroIdeas.entries.forEach { opcion -> ChipFiltro(nombreFiltro(opcion), opcion == filtro, onClick = { onFiltro(opcion) }) }
    }
}

/** El vacío de Baloo dentro de algo que se desplaza: con la letra al 200 % no se corta. */
@Composable
private fun VacioDesplazable(margen: PaddingValues, texto: String, accion: String? = null, onAccion: (() -> Unit)? = null) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val alto = maxHeight
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(
                Modifier.fillMaxWidth().heightIn(min = alto).padding(top = margen.calculateTopPadding(), bottom = margen.calculateBottomPadding()),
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
    datos: EstadoIdeas.Datos,
    ahora: Instant,
    onFicha: (Ruta.Ficha) -> Unit,
    onMas: (Titulo) -> Unit,
    temporadasEnLaTele: Map<String, Int>,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = margen.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        if (datos.sinConexionDesde != null) {
            item(key = "sinconexion") { Banda(bandaSinConexion(datos.sinConexionDesde, ahora)) }
        }
        if (datos.aviso != null) {
            item(key = "aviso") { Banda(datos.aviso) }
        }
        items(datos.filas, key = { tituloFila(it.clase) }) { fila ->
            val temporadas = (fila.clase as? ClaseFila.TemporadaNueva)?.temporadas
            Seccion(tituloFila(fila.clase)) {
                LazyRow(contentPadding = PaddingValues(horizontal = Lado), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(fila.titulos, key = { it.clave }) { titulo ->
                        val ficha = titulo.ficha()
                        Cartel(
                            url = titulo.cartel,
                            titulo = titulo.titulo,
                            logoPlataforma = titulo.plataformas.firstOrNull()?.logoUrl,
                            // En la temporada nueva, cuál: con la numeración de la tele en cuanto se sepa.
                            pie = temporadas?.get(titulo.clave)?.let { pieTemporada(temporadasEnLaTele[titulo.clave] ?: it) },
                            ancho = AnchoCartel,
                            onClick = ficha?.let { { onFicha(it) } },
                            onLongClick = { onMas(titulo) },
                            descripcion = descripcionCartel(titulo, null),
                        )
                    }
                }
            }
        }
    }
}

/** «Sin conexión · actualizado hace 2 h» o una causa, sin color. */
@Composable
private fun Banda(texto: String) {
    Box(
        Modifier.padding(horizontal = Lado).fillMaxWidth()
            .translucido(RoundedCornerShape(Formas.Pequeno), conTexto = true)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Texto(texto, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Seccion(titulo: String, contenido: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Texto(
            titulo, estilo = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = Lado).semantics { heading() },
        )
        contenido()
    }
}

/** Los esqueletos ocupan lo mismo que las filas con datos, con sus títulos: al llegar, nada salta. */
@Composable
private fun Esqueletos(margen: PaddingValues) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        listOf("Para ti", "Lo que se está viendo esta semana", "Lo más visto del mes").forEach { titulo ->
            Seccion(titulo) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState(), enabled = false).padding(horizontal = Lado),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    repeat(5) { Esqueleto(RoundedCornerShape(Formas.Pequeno), Modifier.width(AnchoCartel).aspectRatio(2f / 3f)) }
                }
            }
        }
        Spacer(Modifier.height(margen.calculateBottomPadding()))
    }
}

private val AHORA_EJEMPLO = Instant.parse("2026-10-25T10:00:00Z")
private val EJEMPLO = EstadoIdeas.Datos(
    filas = listOf(
        FilaIdeas(ClaseFila.ParaTi, (1..6).map { Titulo(if (it % 2 == 0) Tipo.SERIE else Tipo.PELICULA, Ids(it), "Título $it") }),
        FilaIdeas(
            ClaseFila.PorqueViste(Titulo(Tipo.PELICULA, Ids(14), "Marea")),
            (7..12).map { Titulo(Tipo.PELICULA, Ids(it), "Película $it") },
        ),
    ),
    sinConexionDesde = AHORA_EJEMPLO.minusSeconds(7_200),
)

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, heightDp = 760)
@Composable
private fun VistaIdeas() = TemaBalooTV {
    ContenidoIdeas(EJEMPLO, FiltroIdeas.Todo, AHORA_EJEMPLO, {}, {}, {}, {}, {}, {})
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, heightDp = 760)
@Composable
private fun VistaIdeasCargando() = TemaBalooTV {
    ContenidoIdeas(EstadoIdeas.Cargando, FiltroIdeas.Series, AHORA_EJEMPLO, {}, {}, {}, {}, {}, {})
}
