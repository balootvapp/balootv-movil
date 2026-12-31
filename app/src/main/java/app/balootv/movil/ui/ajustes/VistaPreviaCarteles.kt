package app.balootv.movil.ui.ajustes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.balootv.cerebro.carteles.EjemploCartel
import app.balootv.cerebro.carteles.FilaDeMuestra
import app.balootv.cerebro.carteles.InicioDeMuestra
import app.balootv.cerebro.carteles.OpcionesCarteles
import app.balootv.cerebro.carteles.SeguirDeMuestra
import app.balootv.cerebro.carteles.TextosVistaPrevia
import app.balootv.cerebro.nota.EstadoMdblist
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.carteles.BuscadorDeEjemplos
import app.balootv.movil.carteles.LocalCarteles
import app.balootv.movil.carteles.MdblistEnUso
import app.balootv.movil.carteles.MuestraCarteles
import app.balootv.movil.carteles.anchoSeguirViendo
import app.balootv.movil.carteles.conTamanoDeCartel
import app.balootv.movil.ui.componentes.BotonSecundario
import app.balootv.movil.ui.componentes.CartelDeEjemplo
import app.balootv.movil.ui.componentes.Icono
import app.balootv.movil.ui.componentes.Iconos
import app.balootv.movil.ui.componentes.TarjetaEnCurso
import app.balootv.movil.ui.tema.Ancho
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.LocalDiseno
import app.balootv.movil.ui.tema.Texto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Lo que la vista previa de «Carteles» necesita de fuera: los títulos de muestra y la clave de MDBList. */
@HiltViewModel
class VistaPreviaViewModel @Inject constructor(
    private val buscador: BuscadorDeEjemplos,
    private val mdblist: MdblistEnUso,
) : ViewModel() {
    val muestra: StateFlow<MuestraCarteles?> get() = buscador.muestra
    val estadoMdblist: StateFlow<EstadoMdblist> get() = mdblist.estado

    fun pedirMuestra() = buscador.pedir()

    /** Comprueba y guarda la clave pegada; [hecho] recibe por qué no vale, o null si ha quedado guardada. */
    fun probarClave(escrito: String, hecho: (String?) -> Unit) {
        viewModelScope.launch {
            val motivo = mdblist.probar(escrito)
            if (motivo == null) buscador.renovar()
            hecho(motivo)
        }
    }

    fun quitarClave(hecho: () -> Unit) {
        viewModelScope.launch {
            mdblist.quitar()
            buscador.renovar()
            hecho()
        }
    }
}

/** Qué enseña el cartel grande: lo decide la última fila tocada, para que en él se note lo que esa fila cambia. */
@Stable
class VistaPrevia {
    var caso by mutableStateOf(EjemploCartel.SIN_EMPEZAR)
}

val LocalVistaPrevia = compositionLocalOf<VistaPrevia?> { null }

/**
 * Una página de Ajustes › Catálogo › «Carteles» con su vista previa: un solo cartel real, todo lo grande que tiene
 * sentido, que cambia con cada opción, y debajo «Ver en pantalla», que abre un Inicio de ejemplo pintado con lo
 * elegido. En vertical el cartel queda fijo arriba, con el botón a su lado para no quitarle alto a la lista, y las
 * opciones se desplazan debajo; sus menús se abren sin tapar el cartel ([SitioDelMenu]). En horizontal y en la tablet
 * ([aUnLado]), el cartel va a un lado. Mide siempre lo mismo: «Tamaño de los carteles» se ve en el Inicio de ejemplo.
 */
@Composable
fun ConVistaPrevia(
    modifier: Modifier = Modifier,
    aUnLado: Boolean = false,
    viewModel: VistaPreviaViewModel = hiltViewModel(),
    contenido: @Composable ColumnScope.() -> Unit,
) {
    val muestra by viewModel.muestra.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.pedirMuestra() }
    val o = LocalCarteles.current.opciones
    val previa = remember { VistaPrevia() }
    var enPantalla by rememberSaveable { mutableStateOf(false) }
    if (enPantalla) InicioDeEjemplo(muestra, o) { enPantalla = false }
    // Buscados y sin ninguno: no hay conexión ni nada guardado. Mientras se buscan no se dice nada.
    val sinMuestra = muestra?.let { it.ejemplos == null } == true
    CompositionLocalProvider(LocalVistaPrevia provides previa) {
        BoxWithConstraints(modifier.fillMaxSize()) {
            val apaisado = aUnLado || maxWidth > maxHeight
            val grande: @Composable (Dp) -> Unit = { ancho -> CartelDeEjemplo(muestra?.ejemplos?.de(previa.caso), previa.caso, o, ancho, grande = true) }
            val boton: @Composable (Modifier) -> Unit = { m ->
                Column(m, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (sinMuestra) {
                        Texto(TextosVistaPrevia.SIN_CONEXION, color = Colores.Texto2, estilo = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                    }
                    BotonSecundario(TextosVistaPrevia.BOTON, { enPantalla = true }, Modifier.fillMaxWidth(), habilitado = !sinMuestra)
                }
            }
            if (apaisado) {
                // Lo que cabe de alto con el botón debajo. En el panel de la tablet, con la lista de Ajustes al lado, el
                // cartel se queda en tres décimos del ancho para que las opciones tengan sitio; si no, en dos quintos.
                val alto = (maxHeight - ALTO_BOTON - 34.dp).coerceIn(ALTO_MINIMO, ALTO_MAXIMO)
                val ancho = minOf(alto * 2 / 3, maxWidth * if (aUnLado) PARTE_EN_PANEL else 0.4f)
                Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Box(Modifier.fillMaxHeight().padding(vertical = 8.dp), contentAlignment = Alignment.TopCenter) {
                        Column(Modifier.width(maxOf(ancho, ANCHO_MINIMO_BOTON)), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            grande(ancho)
                            boton(Modifier.fillMaxWidth())
                        }
                    }
                    Column(
                        Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp), content = contenido,
                    )
                }
            } else {
                val alto = (maxHeight * PARTE_DEL_CARTEL).coerceIn(ALTO_MINIMO, ALTO_MAXIMO)
                // Lo que queda para la lista. Un menú más alto que esto menos su fila taparía el cartel.
                val sitio = remember(maxHeight, alto) { SitioDelMenu(maxHeight - alto - 16.dp) }
                Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        grande(alto * 2 / 3)
                        // En la tablet en vertical el hueco es muy ancho: el botón no se estira de lado a lado.
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { boton(Modifier.widthIn(max = ANCHO_MAXIMO_BOTON)) }
                    }
                    CompositionLocalProvider(LocalSitioDelMenu provides sitio) {
                        Column(
                            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp), content = contenido,
                        )
                    }
                }
            }
        }
    }
}

/** En vertical, la parte del alto que ocupa el cartel: grande, y aún quedan a la vista cinco opciones en un móvil de 360 × 792 dp. */
private const val PARTE_DEL_CARTEL = 0.3f
/** En el panel de la tablet, la parte del ancho que ocupa el cartel como mucho. */
private const val PARTE_EN_PANEL = 0.3f

/**
 * Dónde cabe el menú de una fila ([FilaConMenu]) cuando encima hay algo que no debe tapar (el cartel de la vista previa):
 * antes de abrirse, la lista sube la fila hasta arriba, y el menú no pasa de lo que queda debajo de ella en [altoLista].
 */
class SitioDelMenu(val altoLista: Dp) {
    /**
     * El alto que puede tener el menú de [opciones] opciones de una fila de [altoFila], con el margen que Material 3
     * deja con el borde. Si no caben todas, se corta por la mitad de una, para que se vea que debajo hay más.
     */
    fun altoMaximo(altoFila: Dp, opciones: Int): Dp {
        val hay = (altoLista - altoFila - MARGEN).coerceAtLeast(MINIMO)
        return MenuConMedia.alto(hay.value, opciones)?.dp ?: hay
    }

    private companion object {
        // Los 48 dp de Material 3 y las barras del sistema, que la lista pisa y el menú no.
        val MARGEN = 104.dp
        /** Tres opciones: menos no es un menú. */
        val MINIMO = 152.dp
    }
}

/**
 * Las cuentas de un menú que no cabe entero (en dp): termina siempre en media opción, nunca justo entre dos, y al
 * abrirse baja hasta la elegida si queda fuera.
 */
object MenuConMedia {
    /** El alto de una opción de menú de Material 3 y el relleno de arriba y de abajo del menú, que no se desplaza con las opciones. */
    const val OPCION = 48f
    const val RELLENO = 8f

    /** Las opciones que se ven enteras en [disponible] dejando media más a la vista. */
    fun enteras(disponible: Float): Int = ((disponible - 2 * RELLENO - OPCION / 2) / OPCION).toInt().coerceAtLeast(1)

    /** El alto del menú; null si las [opciones] caben todas en [disponible] y no hay que cortar. */
    fun alto(disponible: Float, opciones: Int): Float? =
        if (2 * RELLENO + OPCION * opciones <= disponible) null else 2 * RELLENO + OPCION * enteras(disponible) + OPCION / 2

    /** Cuánto baja el menú al abrirse para que la [elegida] se vea entera, con media más debajo si la hay. */
    fun desplazado(disponible: Float, opciones: Int, elegida: Int): Float {
        val alto = alto(disponible, opciones) ?: return 0f
        val enteras = enteras(disponible)
        if (elegida < enteras) return 0f
        return ((elegida - enteras + 1) * OPCION).coerceAtMost(2 * RELLENO + OPCION * opciones - alto)
    }
}

val LocalSitioDelMenu = compositionLocalOf<SitioDelMenu?> { null }
private val ALTO_MINIMO = 150.dp
private val ALTO_MAXIMO = 440.dp
private val ALTO_BOTON = 48.dp
private val ANCHO_MINIMO_BOTON = 180.dp
private val ANCHO_MAXIMO_BOTON = 280.dp

/**
 * El Inicio de ejemplo a pantalla completa, encima de Ajustes: «Seguir viendo» y tres filas, siempre con los mismos
 * títulos reales y en el mismo estado, con los carteles como dice [o] (estilo, tamaño, notas, etiquetas y marcas).
 * Nada se toca salvo la flecha de volver; Atrás lo cierra y Ajustes sigue donde estaba.
 */
@Composable
private fun InicioDeEjemplo(muestra: MuestraCarteles?, o: OpcionesCarteles, onCerrar: () -> Unit) {
    val inicio = remember(muestra?.titulos) { InicioDeMuestra.de(muestra?.titulos.orEmpty()) }
    Dialog(onDismissRequest = onCerrar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Colores.Fondo) {
            Column {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onCerrar) { Icono(Iconos.Atras, Frases.ajustes.volverAAjustes, color = Colores.Texto) }
                    Texto(TextosVistaPrevia.TITULO, estilo = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 4.dp).semantics { heading() })
                }
                if (muestra?.completa == true && inicio.vacio) {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Texto(TextosVistaPrevia.SIN_CONEXION_INICIO, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                    }
                    return@Column
                }
                val anchoCartel = when (LocalDiseno.current.ancho) {
                    Ancho.COMPACTO -> 104.dp
                    Ancho.MEDIO -> 120.dp
                    Ancho.EXPANDIDO -> 136.dp
                }.conTamanoDeCartel()
                val anchoSeguir = anchoSeguirViendo(LADO)
                LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    if (inicio.seguir.isNotEmpty()) item(key = "seguir") { SeguirDeEjemplo(inicio.seguir, anchoSeguir) }
                    items(inicio.filas, key = { it.clave }) { fila -> FilaDeEjemplo(fila, o, anchoCartel) }
                    // El sitio de las filas que aún no han llegado.
                    if (muestra?.completa != true) items(InicioDeMuestra.FILAS - inicio.filas.size, key = { "hueco-$it" }) { FilaPorLlegar(anchoCartel) }
                }
            }
        }
    }
}

private val LADO = 16.dp

@Composable
private fun TituloDeFila(texto: String) {
    Texto(texto, estilo = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = LADO).semantics { heading() })
}

/** «Seguir viendo», con las tarjetas del Inicio de verdad y su mismo ancho, que crece con el tamaño de los carteles. */
@Composable
private fun SeguirDeEjemplo(tarjetas: List<SeguirDeMuestra>, ancho: Dp) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TituloDeFila(TextosVistaPrevia.SEGUIR)
        LazyRow(contentPadding = PaddingValues(horizontal = LADO), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(tarjetas, key = { it.titulo.item.id }) { t ->
                TarjetaEnCurso(
                    url = t.titulo.fondo ?: t.titulo.cartel, titulo = t.titulo.nombre, detalle = t.detalle,
                    progreso = t.progreso.takeUnless { t.siguiente }, onClick = null, ancho = ancho, siguiente = t.siguiente,
                )
            }
        }
    }
}

@Composable
private fun FilaDeEjemplo(fila: FilaDeMuestra, o: OpcionesCarteles, ancho: Dp) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TituloDeFila(fila.titulo)
        LazyRow(contentPadding = PaddingValues(horizontal = LADO), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(fila.carteles, key = { it.titulo.item.id }) { c -> CartelDeEjemplo(c.titulo, c.caso, o, ancho) }
        }
    }
}

@Composable
private fun FilaPorLlegar(ancho: Dp) {
    Row(Modifier.padding(start = LADO, top = 30.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(4) { Box(Modifier.width(ancho).aspectRatio(2f / 3f).clip(RoundedCornerShape(Formas.Pequeno)).background(Colores.Superficie)) }
    }
}
