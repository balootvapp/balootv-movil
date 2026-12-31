package app.balootv.movil.ui.componentes

import android.widget.Toast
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
import androidx.compose.ui.platform.LocalContext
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
import app.balootv.movil.dominio.AccionesEpisodio
import app.balootv.movil.dominio.AccionesTitulo
import app.balootv.movil.dominio.Episodio
import app.balootv.movil.dominio.EpisodioTele
import app.balootv.movil.dominio.Ids
import app.balootv.movil.dominio.OpcionesTitulo
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.episodios.EpisodioDelMenu
import app.balootv.movil.ui.lista.metaTitulo
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Texto
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Las opciones de la hoja de un título y aplicarlas; lo que hacen está en `AccionesTituloConCola`. */
@HiltViewModel
class AccionesTituloViewModel @Inject constructor(
    private val acciones: AccionesTitulo,
    private val queToca: EpisodioDelMenu,
    private val deEpisodio: AccionesEpisodio,
) : ViewModel() {
    /** Lo guardado sale al momento; el episodio que toca, que hay que preguntarlo, se añade cuando se sabe. */
    fun opciones(titulo: Titulo, enEstrenos: Boolean = false, deLaTarjeta: EpisodioTele? = null): Flow<List<AccionTitulo>> = combine(
        acciones.opciones(titulo, enEstrenos),
        flow { emit(null); emit(queToca.de(titulo, deLaTarjeta)) },
        OpcionesTitulo::conElQueToca,
    )

    private val _avisos = MutableSharedFlow<String>(extraBufferCapacity = 2)

    /** Lo que ha pasado al dejar de seguir una serie o al volver a seguirla: su fila se va y hay que decir dónde se deshace. */
    val avisos: SharedFlow<String> = _avisos.asSharedFlow()

    /** Se aplica aunque la pantalla se cierre justo después: `aplicar` no se cancela a medias. */
    fun aplicar(titulo: Titulo, accion: AccionTitulo) {
        viewModelScope.launch {
            if (accion == AccionTitulo.DejarDeSeguir || accion == AccionTitulo.VolverASeguir) {
                val seguir = accion == AccionTitulo.VolverASeguir
                _avisos.emit(avisoSeguir(titulo.titulo, seguir, acciones.seguir(titulo, seguir)))
            } else if (accion is AccionTitulo.MarcarQueToca) {
                // Solo se ofrece cuando ya se sabe lo visto.
                deEpisodio.poner(accion.serie, listOf(accion.episodio), visto = true, sabido = true)
            } else {
                acciones.aplicar(titulo, accion)
            }
        }
    }
}

/** De qué cartel es la hoja. [enEstrenos]: de una fila de estrenos. [episodio]: el que anuncia su tarjeta de «Seguir viendo». */
data class CartelDeHoja(val titulo: Titulo, val enEstrenos: Boolean = false, val episodio: EpisodioTele? = null)

/**
 * Lo que [contenido] pinta, con la hoja de la pulsación larga por encima: [contenido] recibe con qué abrirla para un
 * título (y el episodio de su tarjeta, si es de «Seguir viendo»), y con qué abrirla en una fila de estrenos de las series que se siguen, donde ofrece «Dejar de seguir». [onHoja] dice si está abierta, para que la barra inferior se aparte. Con la hoja abierta, TalkBack no
 * recorre lo de debajo.
 */
@Composable
fun ConHojaAcciones(
    onHoja: (Boolean) -> Unit = {},
    primera: ((Titulo) -> DeEsaVez?)? = null,
    contenido: @Composable (abrir: (Titulo, EpisodioTele?) -> Unit, abrirEstreno: (Titulo) -> Unit) -> Unit,
) {
    // Todo en uno solo: dos [rememberRetenido] en la misma función compartirían sitio.
    var abierta by rememberRetenido<CartelDeHoja?>(null)
    val elegido = abierta?.titulo
    LaunchedEffect(elegido != null) { onHoja(elegido != null) }
    DisposableEffect(Unit) { onDispose { onHoja(false) } }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().then(if (elegido != null) Modifier.clearAndSetSemantics {} else Modifier)) {
            contenido({ t, e -> abierta = CartelDeHoja(t, episodio = e) }, { abierta = CartelDeHoja(it, enEstrenos = true) })
        }
        HojaAccionesTitulo(abierta, onCerrar = { abierta = null }, deEsaVez = elegido?.let { primera?.invoke(it) })
    }
}

/**
 * La primera fila propia de una pantalla: [texto] es el botón. Con [quitaVisto] desmarca una o varias veces concretas (Historial) y
 * sustituye a los «Marcar como no vista» de siempre, que quitan todas las veces. Ahí tampoco sale el episodio que toca, que es otro.
 */
class DeEsaVez(val texto: String, val quitaVisto: Boolean = false, val alTocar: () -> Unit)

/** Las [opciones] que quedan debajo de la fila propia de la pantalla, si la hay. */
internal fun conPrimera(vez: DeEsaVez?, opciones: List<AccionTitulo>): List<AccionTitulo> =
    if (vez?.quitaVisto != true) opciones else opciones.filterNot { it in QUITAN_TODAS || it is AccionTitulo.MarcarQueToca }

/**
 * La hoja de la pulsación larga (Inicio, Historial y el «⋯» de la ficha): el título arriba y solo las acciones
 * que aplican. Al tocar una, se aplica al momento y la hoja se cierra, sin «Deshacer»; solo lo que no tiene vuelta
 * (quitar de lo visto una serie entera) pregunta antes ([BotonesAcciones]).
 */
@Composable
fun HojaAccionesTitulo(
    cartel: CartelDeHoja?,
    onCerrar: () -> Unit,
    deEsaVez: DeEsaVez? = null,
    viewModel: AccionesTituloViewModel = hiltViewModel(),
) {
    val contexto = LocalContext.current
    LaunchedEffect(viewModel) { viewModel.avisos.collect { Toast.makeText(contexto, it, Toast.LENGTH_LONG).show() } }
    Hoja(visible = cartel != null, onCerrar = onCerrar) {
        // Mientras baja al cerrarse, la hoja sigue enseñando lo último elegido, con las opciones de antes de tocar.
        var ultimo by remember { mutableStateOf<CartelDeHoja?>(null) }
        var ultimaVez by remember { mutableStateOf<DeEsaVez?>(null) }
        if (cartel != null) {
            ultimo = cartel
            ultimaVez = deEsaVez
        }
        ultimo?.let { de ->
            val elegido = de.titulo
            val vivas by remember(elegido.clave, de.enEstrenos, de.episodio) { viewModel.opciones(elegido, de.enEstrenos, de.episodio) }
                .collectAsStateWithLifecycle(emptyList())
            var opciones by remember(elegido.clave, de.enEstrenos, de.episodio) { mutableStateOf(vivas) }
            if (cartel != null) opciones = vivas
            val vez = ultimaVez
            ContenidoHojaAcciones(
                elegido, conPrimera(vez, opciones),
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
internal fun ContenidoHojaAcciones(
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
        // El episodio que toca llega un momento después: encima del todo, para no mover los demás botones bajo el dedo.
        val (deEpisodio, demas) = opciones.partition { it is AccionTitulo.MarcarQueToca }
        if (deEpisodio.isNotEmpty()) BotonesAcciones(deEpisodio, onAccion)
        if (primero != null) BotonSecundario(primero.first, primero.second, Modifier.fillMaxWidth())
        BotonesAcciones(demas, onAccion)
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
