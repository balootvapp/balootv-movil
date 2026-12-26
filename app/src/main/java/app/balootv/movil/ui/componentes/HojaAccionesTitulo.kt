package app.balootv.movil.ui.componentes

import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import app.balootv.movil.dominio.AccionTitulo
import app.balootv.movil.dominio.AccionesTitulo
import app.balootv.movil.dominio.Episodio
import app.balootv.movil.dominio.Ids
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.ui.lista.metaTitulo
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Texto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Las opciones de la hoja de un título y aplicarlas; lo que hacen está en `AccionesTituloConCola`. */
@HiltViewModel
class AccionesTituloViewModel @Inject constructor(private val acciones: AccionesTitulo) : ViewModel() {
    fun opciones(titulo: Titulo): Flow<List<AccionTitulo>> = acciones.opciones(titulo)

    /** Se aplica aunque la pantalla se cierre justo después: `aplicar` no se cancela a medias. */
    fun aplicar(titulo: Titulo, accion: AccionTitulo) {
        viewModelScope.launch { acciones.aplicar(titulo, accion) }
    }
}

/**
 * Lo que [contenido] pinta, con la hoja de la pulsación larga por encima: [contenido] recibe con qué abrirla para un
 * título. [onHoja] dice si está abierta, para que la barra inferior se aparte. Con la hoja abierta, TalkBack no
 * recorre lo de debajo.
 */
@Composable
fun ConHojaAcciones(
    onHoja: (Boolean) -> Unit = {},
    primera: ((Titulo) -> DeEsaVez?)? = null,
    contenido: @Composable (abrir: (Titulo) -> Unit) -> Unit,
) {
    var elegido by rememberRetenido<Titulo?>(null)
    LaunchedEffect(elegido != null) { onHoja(elegido != null) }
    DisposableEffect(Unit) { onDispose { onHoja(false) } }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().then(if (elegido != null) Modifier.clearAndSetSemantics {} else Modifier)) {
            contenido { elegido = it }
        }
        HojaAccionesTitulo(elegido, onCerrar = { elegido = null }, deEsaVez = elegido?.let { primera?.invoke(it) })
    }
}

/**
 * Desmarcar una o varias veces concretas del historial (pantalla Historial): [texto] es el botón, que va el primero,
 * y sustituye a los «Marcar como no vista» de siempre, que quitan todas las veces.
 */
class DeEsaVez(val texto: String, val alTocar: () -> Unit)

/**
 * La hoja de la pulsación larga (Inicio, Historial y el «⋯» de la ficha): el título arriba y solo las acciones
 * que aplican. Al tocar una, se aplica al momento y la hoja se cierra, sin «Deshacer»; solo lo que no tiene vuelta
 * (quitar de lo visto una serie entera) pregunta antes ([BotonesAcciones]).
 */
@Composable
fun HojaAccionesTitulo(
    titulo: Titulo?,
    onCerrar: () -> Unit,
    deEsaVez: DeEsaVez? = null,
    viewModel: AccionesTituloViewModel = hiltViewModel(),
) {
    Hoja(visible = titulo != null, onCerrar = onCerrar) {
        // Mientras baja al cerrarse, la hoja sigue enseñando lo último elegido, con las opciones de antes de tocar.
        var ultimo by remember { mutableStateOf<Titulo?>(null) }
        var ultimaVez by remember { mutableStateOf<DeEsaVez?>(null) }
        if (titulo != null) {
            ultimo = titulo
            ultimaVez = deEsaVez
        }
        ultimo?.let { elegido ->
            val vivas by remember(elegido.clave) { viewModel.opciones(elegido) }.collectAsStateWithLifecycle(emptyList())
            var opciones by remember(elegido.clave) { mutableStateOf(vivas) }
            if (titulo != null) opciones = vivas
            val vez = ultimaVez
            val mostradas = if (vez == null) opciones else opciones.filterNot { it in QUITAN_TODAS }
            ContenidoHojaAcciones(
                elegido, mostradas,
                primero = vez?.let { it.texto to { it.alTocar(); onCerrar() } },
            ) { accion ->
                viewModel.aplicar(elegido, accion)
                onCerrar()
            }
        }
    }
}

private val QUITAN_TODAS = setOf(AccionTitulo.MarcarNoVista, AccionTitulo.MarcarSerieNoVista)

@Composable
private fun ContenidoHojaAcciones(
    titulo: Titulo,
    opciones: List<AccionTitulo>,
    primero: Pair<String, () -> Unit>? = null,
    onAccion: (AccionTitulo) -> Unit,
) {
    // Con la letra al 200 % no cabe: la [Hoja] se desplaza por dentro (aquí no, que dos anidados cierran la app).
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Cartel(titulo.cartel, titulo.titulo, null, null, ancho = AnchoCartelHoja, descripcion = null)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Texto(titulo.titulo, estilo = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Texto(metaTitulo(titulo), color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
            }
        }
        if (primero != null) BotonSecundario(primero.first, primero.second, Modifier.fillMaxWidth())
        BotonesAcciones(opciones, onAccion)
    }
}

/**
 * Un botón por acción, a lo ancho; también en la hoja de Mi lista. Lo que no tiene vuelta ([preguntaAccion]) pregunta
 * antes y la hoja sigue abierta hasta que se responde.
 */
@Composable
fun BotonesAcciones(opciones: List<AccionTitulo>, onAccion: (AccionTitulo) -> Unit) {
    var preguntando by remember { mutableStateOf<Pair<AccionTitulo, Pregunta>?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        opciones.forEach { accion ->
            BotonSecundario(textoAccion(accion), {
                val pregunta = preguntaAccion(accion)
                if (pregunta == null) onAccion(accion) else preguntando = accion to pregunta
            }, Modifier.fillMaxWidth())
        }
    }
    preguntando?.let { (accion, pregunta) ->
        DialogoConfirmar(pregunta, onSi = { preguntando = null; onAccion(accion) }, onNo = { preguntando = null })
    }
}

private val AnchoCartelHoja = 62.dp

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, heightDp = 520)
@Composable
private fun VistaHojaAcciones() = TemaBalooTV {
    Hoja(visible = true, onCerrar = {}) {
        ContenidoHojaAcciones(
            Titulo(Tipo.SERIE, Ids(13), "Los Ferrán", anio = 2011, temporadas = 8),
            listOf(
                AccionTitulo.AnadirAMiLista,
                AccionTitulo.MarcarEpisodio(Episodio(1, 4, null, null)),
                AccionTitulo.MarcarSerie,
                AccionTitulo.QuitarDeSeguirViendo,
            ),
        ) {}
    }
}
