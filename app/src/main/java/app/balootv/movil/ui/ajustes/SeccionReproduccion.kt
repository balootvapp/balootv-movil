package app.balootv.movil.ui.ajustes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.balootv.cerebro.fuentes.AudioDelAnime
import app.balootv.cerebro.fuentes.CalidadAutomatica
import app.balootv.cerebro.addons.ServicioIncluido
import app.balootv.cerebro.servicio.Servicio
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.descargas.RepositorioDescargas
import app.balootv.movil.preferencias.AlmacenPreferencias
import app.balootv.movil.preferencias.CalidadDescarga
import app.balootv.movil.preferencias.Preferencias
import app.balootv.movil.ui.componentes.BotonPrincipal
import app.balootv.movil.ui.componentes.BotonSecundario
import app.balootv.movil.ui.componentes.Campo
import app.balootv.movil.ui.componentes.EjemploDeFuentes
import app.balootv.cerebro.fuentes.EjemploEnlaces
import app.balootv.cerebro.fuentes.MostrarServicio
import app.balootv.cerebro.fuentes.VistaEnlaces
import app.balootv.cerebro.fuentes.VistaEnlacesAparato
import app.balootv.movil.ui.componentes.Hoja
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Texto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ReproduccionAjustesViewModel @Inject constructor(
    private val almacen: AlmacenPreferencias,
    private val descargas: RepositorioDescargas,
) : ViewModel() {

    val preferencias: StateFlow<Preferencias> =
        almacen.preferencias.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Preferencias())

    fun calidad(c: CalidadDescarga) {
        viewModelScope.launch { almacen.calidadDescarga(c) }
    }

    fun calidadAutomatica(c: CalidadAutomatica) {
        viewModelScope.launch { almacen.calidadAutomatica(c) }
    }

    /** «Cómo mostrar los enlaces»: se guarda y vale ya para la próxima lista que se abra. */
    fun vistaEnlaces(v: VistaEnlaces) {
        VistaEnlacesAparato.actual = v
        viewModelScope.launch { almacen.vistaEnlaces(v) }
    }

    fun audioAnime(a: AudioDelAnime) {
        viewModelScope.launch { almacen.audioAnime(a) }
    }

    fun preguntarSiempre(si: Boolean) {
        viewModelScope.launch { almacen.preguntarSiempre(si) }
    }

    fun siguienteAutomatico(si: Boolean) {
        viewModelScope.launch { almacen.siguienteAutomatico(si) }
    }

    fun soloWifi(si: Boolean) {
        viewModelScope.launch {
            almacen.soloWifi(si)
            // Lo que esperaba wifi (o bajaba con datos) se vuelve a programar con la condición nueva.
            descargas.seguirSiHace(reemplazar = true)
        }
    }
}

/**
 * Ajustes › Servicios: una fila por servicio, los activos primero en su orden con su puesto y su estado; los demás,
 * una línea («Real-Debrid · Sin clave»). Tocar uno abre sus acciones en una hoja (en la tablet, un panel).
 */
@Composable
fun ColumnScope.SeccionServicios(claves: ClavesViewModel = hiltViewModel()) {
    val estado by claves.servicio.collectAsStateWithLifecycle()
    // La hoja abierta y lo escrito en ella, con el modelo: no se pierden al girar ni al pasar de uno a dos paneles.
    var abierto by recordarEn<String?>(claves.borradores, "servicios.hoja", null)
    val elegido = abierto?.let { n -> Servicio.entries.firstOrNull { it.name == n } }
    ExplicacionAjustes(
        if (estado.activos.activos.size > 1) TextosFuentes.AYUDA_ORDEN
        else Frases.fuentes.explicaServicios(ServicioIncluido.NO_HACE_FALTA),
    )
    GrupoAjustes {
        estado.filas.forEachIndexed { i, s ->
            if (i > 0) SeparadorAjustes(conIcono = false)
            val puesto = estado.activos.puesto(s)
            if (puesto == null) {
                FilaAjuste(Frases.fuentes.sinClaveEn(s.nombre), onClick = { abierto = s.name; claves.olvidarAviso() })
            } else {
                FilaAjuste(
                    Frases.ajustes.puestoYEstado(puesto + 1, s.nombre),
                    TextosFuentes.estado(true, estado.estados[s]),
                    onClick = { abierto = s.name; claves.olvidarAviso() },
                )
            }
        }
    }
    Hoja(visible = elegido != null, onCerrar = { abierto = null }) {
        elegido?.let { s ->
            AccionesServicio(
                s, estado,
                onGuardar = { c -> claves.guardarClave(s, c) { if (it) abierto = null } },
                onQuitar = { claves.quitar(s); abierto = null },
                onMover = { paso -> claves.mover(s, paso) },
                onEscribir = claves::olvidarAviso,
                borradores = claves.borradores,
            )
        }
    }
}

/**
 * Lo que se puede hacer con un servicio: pegar la clave (sin clave, el campo sale ya abierto) o cambiarla, subirlo o
 * bajarlo un puesto y quitarlo (en dos toques).
 */
@Composable
private fun ColumnScope.AccionesServicio(
    s: Servicio,
    estado: EstadoServicios,
    onGuardar: (String) -> Unit,
    onQuitar: () -> Unit,
    onMover: (Int) -> Unit,
    onEscribir: () -> Unit,
    borradores: SavedStateHandle,
) {
    val puesto = estado.activos.puesto(s)
    val activo = puesto != null
    var cambiando by recordarEn(borradores, "servicios.${s.name}.cambiando", false)
    var nueva by recordarEn(borradores, "servicios.${s.name}.nueva", "")
    AlCambiarServicios(estado.activos) { nueva = ""; cambiando = false }
    val vale = nueva.length >= TextosFuentes.LARGO_MINIMO && !estado.comprobando
    val guardar = { if (vale) onGuardar(nueva) }

    Texto(if (puesto != null) Frases.ajustes.puestoYEstado(puesto + 1, s.nombre) else s.nombre, estilo = MaterialTheme.typography.titleLarge)
    Texto(
        if (activo) TextosFuentes.estado(true, estado.estados[s]) else Frases.fuentes.sinClavePegala,
        color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium,
    )
    TextosFuentes.ayudaEstado(s, estado.estados[s])?.takeIf { activo }?.let {
        Texto(it, color = Colores.Texto, estilo = MaterialTheme.typography.bodySmall)
    }
    if (!activo || cambiando) {
        Campo(
            nueva, { nueva = it.trim(); onEscribir() }, Frases.fuentes.claveDe(s.nombre),
            capitalizacion = KeyboardCapitalization.None, teclado = KeyboardType.Password,
            oculto = PasswordVisualTransformation(),
            onListo = { guardar() },
        )
        Texto(TextosFuentes.ayudaClave(s), color = Colores.Texto3, estilo = MaterialTheme.typography.bodySmall)
        when {
            estado.comprobando ->
                Texto(Frases.fuentes.comprobandoClaveDe(s.nombre), color = Colores.Texto2, estilo = MaterialTheme.typography.bodySmall)
            estado.aviso != null && estado.avisoDe == s ->
                Texto(estado.aviso.texto, color = Colores.Texto, estilo = MaterialTheme.typography.bodySmall)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BotonPrincipal(Frases.fuentes.guardarLaClave, { guardar() }, habilitado = vale, modifier = Modifier.weight(1f))
            if (cambiando) BotonSecundario(Frases.navegacion.cancelar, { cambiando = false; nueva = ""; onEscribir() }, Modifier.weight(1f))
        }
    } else {
        BotonSecundario(Frases.ajustes.cambiarLaClave, { cambiando = true }, Modifier.fillMaxWidth())
        val varios = estado.activos.activos.size > 1
        if (varios) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BotonSecundario(
                    Frases.ajustes.subir, { onMover(-1) }, Modifier.weight(1f).semantics { contentDescription = Frases.ajustes.moverArriba(s.nombre) },
                    habilitado = puesto != 0,
                )
                BotonSecundario(
                    Frases.ajustes.bajar, { onMover(1) }, Modifier.weight(1f).semantics { contentDescription = Frases.ajustes.moverAbajo(s.nombre) },
                    habilitado = puesto != estado.activos.activos.lastIndex,
                )
            }
        }
        if (!estado.comprobando) DosToques(Frases.fuentes.quitarServicio(s.nombre), Frases.fuentes.otraVezParaQuitarlo, onQuitar, Modifier.fillMaxWidth())
    }
}

/**
 * Ajustes › Fuentes: cuántas hay y, para cambiarlas, el texto con todas (el mismo bloque que la bienvenida). Solo las
 * fuentes de enlaces: «Calidad automática» y «Audio del anime» están en Configuración avanzada. Debajo,
 * «Cómo mostrar los enlaces»: dos enlaces de ejemplo que cambian al tocar las opciones, y qué dice cada fila.
 */
@Composable
fun ColumnScope.SeccionFuentes(claves: ClavesViewModel = hiltViewModel(), reproduccion: ReproduccionAjustesViewModel = hiltViewModel()) {
    val servicio by claves.servicio.collectAsStateWithLifecycle()
    val plantillas by claves.plantillas.collectAsStateWithLifecycle()
    val nombres by claves.nombres.collectAsStateWithLifecycle()
    ExplicacionAjustes(TextosFuentes.QUE_SON_FUENTES)
    BloqueFuentes(plantillas, nombres, servicio, claves::anadirFuentes, claves::quitarFuente, claves::nombrarFuente, claves.borradores)
    val prefs by reproduccion.preferencias.collectAsStateWithLifecycle()
    val vista = prefs.vistaEnlaces
    GrupoAjustes(VistaEnlaces.TITULO) {
        Bloque { EjemploDeFuentes(EjemploEnlaces.filas(vista, varios = servicio.activos.orden.size > 1)) }
        FilaInterruptor(VistaEnlaces.FUENTE, null, vista.fuente) { reproduccion.vistaEnlaces(vista.copy(fuente = it)) }
        SeparadorAjustes(conIcono = false)
        FilaConMenu(
            VistaEnlaces.SERVICIO, vista.servicio.nombre, null, MostrarServicio.entries.map { it.nombre },
            vista.servicio.ordinal, { reproduccion.vistaEnlaces(vista.copy(servicio = MostrarServicio.entries[it])) },
        )
        SeparadorAjustes(conIcono = false)
        FilaInterruptor(VistaEnlaces.FICHERO, null, vista.fichero) { reproduccion.vistaEnlaces(vista.copy(fichero = it)) }
    }
    ExplicacionAjustes(VistaEnlaces.NOTA)
}

/**
 * Ajustes › Descargas: la calidad (en el móvil, una fila que abre el menú; en el panel, las dos opciones) y solo con
 * wifi. Lo que ocupan está en Almacenamiento y en la pestaña Descargas.
 */
@Composable
fun ColumnScope.SeccionDescargas(viewModel: ReproduccionAjustesViewModel = hiltViewModel()) {
    val prefs by viewModel.preferencias.collectAsStateWithLifecycle()
    ExplicacionAjustes(Frases.ajustes.explicaDescargas)
    val calidades = listOf(CalidadDescarga.HD to "1080p", CalidadDescarga.MEJOR to Frases.ajustes.laMejor)
    GrupoAjustes {
        FilaConMenu(
            Frases.ajustes.calidad, calidades.first { it.first == prefs.calidadDescarga }.second, null,
            opciones = calidades.map { it.second },
            elegida = calidades.indexOfFirst { it.first == prefs.calidadDescarga },
            onElegir = { viewModel.calidad(calidades[it].first) },
        )
        SeparadorAjustes(conIcono = false)
        FilaInterruptor(Frases.ajustes.soloWifi, null, prefs.soloWifi, viewModel::soloWifi)
    }
}
