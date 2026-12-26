package app.balootv.movil.ui.ajustes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.balootv.cerebro.ajustes.ConfiguracionAvanzada
import app.balootv.cerebro.catalogo.OpcionesAvanzadas
import app.balootv.cerebro.fuentes.AlmacenListaNegra
import app.balootv.cerebro.fuentes.AudioDelAnime
import app.balootv.cerebro.fuentes.CalidadAutomatica
import app.balootv.cerebro.reproduccion.ComprobacionSubtitulos
import app.balootv.cerebro.reproduccion.FuenteSubtitulos
import app.balootv.cerebro.reproduccion.FuentesSubtitulos
import app.balootv.cerebro.reproduccion.QuitarSubtitulos
import app.balootv.movil.preferencias.AlmacenPreferencias
import app.balootv.movil.preferencias.Preferencias
import app.balootv.movil.ui.componentes.BotonPrincipal
import app.balootv.movil.ui.componentes.BotonSecundario
import app.balootv.movil.ui.componentes.Campo
import app.balootv.movil.ui.componentes.Hoja
import app.balootv.movil.ui.componentes.Iconos
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Texto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Named

/** Lo de Configuración avanzada, para el resumen de su fila (el mismo texto que en Windows). */
internal fun valoresAvanzada(p: Preferencias) = ConfiguracionAvanzada.Valores(
    fuentesSubtitulos = p.fuentesSubtitulos.size,
    calidad = p.calidadAutomatica,
    audioAnime = p.audioAnime,
    soloEstrenoDigital = p.soloEstrenoDigital,
    ocultarVistos = p.ocultarVistos,
    difuminarSinVer = p.difuminarSinVer,
)

/**
 * Ajustes › Configuración avanzada: lo que no hace falta tocar para ver, en los grupos y el orden de la
 * regla común con la tele y Windows. Los nombres de cada ajuste son los de siempre; solo cambian de sitio. Se guarda
 * al tocar, en las mismas preferencias de antes.
 */
@Composable
fun ColumnScope.SeccionAvanzada(
    acciones: AccionesAjustes,
    reproduccion: ReproduccionAjustesViewModel = hiltViewModel(),
    catalogo: PreferenciasViewModel = hiltViewModel(),
    descartados: EnlacesDescartadosViewModel = hiltViewModel(),
) {
    val prefs by reproduccion.preferencias.collectAsStateWithLifecycle()
    ExplicacionAjustes(ConfiguracionAvanzada.EXPLICACION)
    GrupoAjustes(ConfiguracionAvanzada.Grupo.SUBTITULOS.titulo) {
        FilaAjuste(
            ConfiguracionAvanzada.FUENTES_SUBTITULOS, ConfiguracionAvanzada.resumenFuentesSubtitulos(prefs.fuentesSubtitulos),
            Iconos.Subtitulos, onClick = { acciones.onAbrir(PaginaAjustes.FUENTES_SUBTITULOS) },
        )
    }
    // Cómo elige sola la fuente (regla común con la tele): los mismos nombres y textos en las tres apps.
    GrupoAjustes(ConfiguracionAvanzada.Grupo.REPRODUCCION.titulo) {
        // Debajo del nombre, qué hace la opción elegida.
        FilaConMenu(
            CalidadAutomatica.TITULO, prefs.calidadAutomatica.nombre, null, CalidadAutomatica.entries.map { it.nombre },
            prefs.calidadAutomatica.ordinal, { reproduccion.calidadAutomatica(CalidadAutomatica.entries[it]) }, ayuda = prefs.calidadAutomatica.ayuda,
        )
        SeparadorAjustes(conIcono = false)
        FilaConMenu(
            AudioDelAnime.TITULO, prefs.audioAnime.nombre, null, AudioDelAnime.entries.map { it.nombre },
            prefs.audioAnime.ordinal, { reproduccion.audioAnime(AudioDelAnime.entries[it]) }, ayuda = prefs.audioAnime.ayuda,
        )
    }
    GrupoAjustes(ConfiguracionAvanzada.Grupo.CATALOGO.titulo) {
        FilaInterruptor(OpcionesAvanzadas.ESTRENO, OpcionesAvanzadas.AYUDA_ESTRENO, prefs.soloEstrenoDigital, catalogo::soloEstrenoDigital)
        SeparadorAjustes(conIcono = false)
        FilaInterruptor(OpcionesAvanzadas.OCULTAR_VISTOS, OpcionesAvanzadas.AYUDA_OCULTAR_VISTOS, prefs.ocultarVistos, catalogo::ocultarVistos)
        SeparadorAjustes(conIcono = false)
        FilaInterruptor(OpcionesAvanzadas.DIFUMINAR_SIN_VER, OpcionesAvanzadas.AYUDA_DIFUMINAR_SIN_VER, prefs.difuminarSinVer, catalogo::difuminarSinVer)
    }
    GrupoAjustes(ConfiguracionAvanzada.Grupo.MANTENIMIENTO.titulo) {
        FilaAjuste(ConfiguracionAvanzada.REPETIR_PASOS, ConfiguracionAvanzada.AYUDA_REPETIR_PASOS, onClick = acciones.onPrimerosPasos)
        SeparadorAjustes(conIcono = false)
        // No lleva a ningún sitio: se hace al tocar y debajo se dice qué ha pasado.
        FilaAjuste(
            ConfiguracionAvanzada.RESTABLECER_DESCARTADOS, ConfiguracionAvanzada.AYUDA_RESTABLECER_DESCARTADOS,
            onClick = descartados::restablecer, final = null, lineasResumen = 8,
        )
    }
    val aviso by descartados.aviso.collectAsStateWithLifecycle()
    Aviso(aviso)
}

/** «Restablecer enlaces descartados»: olvida los apartados a mano y dice si había alguno. */
@HiltViewModel
class EnlacesDescartadosViewModel @Inject constructor(private val listaNegra: AlmacenListaNegra) : ViewModel() {

    private val _aviso = MutableStateFlow<String?>(null)
    val aviso: StateFlow<String?> = _aviso.asStateFlow()

    fun restablecer() {
        viewModelScope.launch {
            _aviso.value = ConfiguracionAvanzada.avisoRestablecer(withContext(Dispatchers.IO) { listaNegra.olvidarApartadas() })
        }
    }
}

/**
 * Cómo va el añadir: comprobando, y lo último que pasó (añadida, rechazada o la única que no se quita). [deQuitar]: el
 * aviso es de «Quitar» y va junto a la lista, no junto al campo.
 */
data class EstadoFuentesSubtitulos(val comprobando: Boolean = false, val aviso: String? = null, val deQuitar: Boolean = false)

@HiltViewModel
class SubtitulosAjustesViewModel @Inject constructor(
    private val almacen: AlmacenPreferencias,
    @Named("fuentes") private val http: OkHttpClient,
) : ViewModel() {

    val fuentes: StateFlow<List<FuenteSubtitulos>> = almacen.preferencias.map { it.fuentesSubtitulos }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FuentesSubtitulos.DE_FABRICA)

    private val _estado = MutableStateFlow(EstadoFuentesSubtitulos())
    val estado: StateFlow<EstadoFuentesSubtitulos> = _estado.asStateFlow()

    /** Comprueba [texto] (su manifiesto, fuera del hilo principal) y, si da subtítulos, la guarda. */
    fun anadir(texto: String, alAnadir: () -> Unit) {
        if (_estado.value.comprobando) return
        _estado.value = EstadoFuentesSubtitulos(comprobando = true)
        viewModelScope.launch {
            val c = withContext(Dispatchers.IO) {
                FuentesSubtitulos.comprobar(texto, almacen.fuentesSubtitulos(), FuentesSubtitulos.pedirCon(http, AGENTE))
            }
            // Si no se pudo guardar (Keystore), ni se limpia el campo ni se dice «Añadida».
            val guardada = c !is ComprobacionSubtitulos.Anadida || almacen.anadirFuenteSubtitulos(c.fuente)
            if (c is ComprobacionSubtitulos.Anadida && guardada) alAnadir()
            _estado.value = EstadoFuentesSubtitulos(aviso = if (guardada) FuentesSubtitulos.texto(c) else null)
        }
    }

    fun quitar(direccion: String) {
        viewModelScope.launch {
            val r = almacen.quitarFuenteSubtitulos(direccion)
            _estado.value = EstadoFuentesSubtitulos(aviso = (r as? QuitarSubtitulos.Unica)?.let(FuentesSubtitulos::texto), deQuitar = true)
        }
    }

    /** Sube ([paso] -1) o baja (1) un puesto la de [direccion]; el orden queda guardado. */
    fun mover(direccion: String, paso: Int) {
        viewModelScope.launch { almacen.moverFuenteSubtitulos(direccion, paso) }
    }

    /** Pone lo [escrito] como nombre de la de [direccion]; vacío o igual que el suyo, vuelve al suyo. */
    fun nombrar(direccion: String, escrito: String) {
        viewModelScope.launch { almacen.nombrarFuenteSubtitulos(direccion, escrito) }
    }

    fun olvidarAviso() {
        if (_estado.value.aviso != null) _estado.value = _estado.value.copy(aviso = null)
    }

    private companion object {
        val AGENTE get() = app.balootv.movil.reproductor.ModuloReproductor.AGENTE
    }
}

/**
 * Ajustes › Configuración avanzada › Fuentes de subtítulos: qué es (sin nombrar ningún proveedor), las instaladas en el
 * orden en que se consultan y el campo para pegar una dirección. Al tocar una, su hoja con «Subir» y «Bajar» (la
 * primera no sube ni la última baja) y «Quitar» en dos toques (la única no se quita y se dice por qué).
 */
@Composable
fun ColumnScope.SeccionFuentesSubtitulos(viewModel: SubtitulosAjustesViewModel = hiltViewModel()) {
    val fuentes by viewModel.fuentes.collectAsStateWithLifecycle()
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    var direccion by rememberSaveable { mutableStateOf("") }
    val anadir = { if (direccion.isNotBlank()) viewModel.anadir(direccion) { direccion = "" } }

    var abierta by rememberSaveable { mutableStateOf<String?>(null) }
    val elegida = fuentes.firstOrNull { it.direccion == abierta }

    ExplicacionAjustes(ConfiguracionAvanzada.EXPLICACION_SUBTITULOS)
    GrupoAjustes {
        fuentes.forEachIndexed { i, f ->
            if (i > 0) SeparadorAjustes(conIcono = false)
            FilaAjuste(f.visible, FuentesSubtitulos.detalle(f), onClick = { viewModel.olvidarAviso(); abierta = f.direccion })
        }
    }
    FuentesSubtitulos.textoOrden(fuentes)?.let { ExplicacionAjustes(it) }
    if (estado.deQuitar) Aviso(estado.aviso)
    Hoja(visible = elegida != null, onCerrar = { abierta = null }) {
        elegida?.let { f ->
            val puesto = fuentes.indexOf(f)
            Texto(f.visible, estilo = MaterialTheme.typography.titleLarge)
            Texto(FuentesSubtitulos.detalle(f), color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
            CambiarNombre(f.visible, f.nombre, clave = f.direccion) { viewModel.nombrar(f.direccion, it) }
            if (fuentes.size > 1) {
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (puesto > 0) BotonSecundario(
                        FuentesSubtitulos.SUBIR, { viewModel.mover(f.direccion, -1) },
                        Modifier.weight(1f).semantics { contentDescription = "Mover ${f.visible} hacia arriba" },
                    )
                    if (puesto < fuentes.lastIndex) BotonSecundario(
                        FuentesSubtitulos.BAJAR, { viewModel.mover(f.direccion, 1) },
                        Modifier.weight(1f).semantics { contentDescription = "Mover ${f.visible} hacia abajo" },
                    )
                }
            }
            DosToques("Quitar", "Toca otra vez para quitarla", { viewModel.quitar(f.direccion); abierta = null })
        }
    }
    GrupoAjustes(ConfiguracionAvanzada.ANADIR) {
        Bloque {
            Campo(
                direccion, { direccion = it.trim(); viewModel.olvidarAviso() }, ConfiguracionAvanzada.SUGERENCIA,
                capitalizacion = KeyboardCapitalization.None, teclado = KeyboardType.Uri, imeAction = ImeAction.Done,
                onListo = { anadir() },
            )
            Texto(ConfiguracionAvanzada.AVISO_CAMPO, color = Colores.Texto3, estilo = MaterialTheme.typography.bodySmall)
            BotonPrincipal(
                if (estado.comprobando) ConfiguracionAvanzada.COMPROBANDO else ConfiguracionAvanzada.ANADIR, { anadir() },
                habilitado = direccion.isNotBlank() && !estado.comprobando, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            if (!estado.deQuitar) Aviso(estado.aviso)
        }
    }
}

/** Lo que pasó al añadir o quitar, junto a donde se hizo; los lectores de pantalla lo leen al cambiar. */
@Composable
private fun Aviso(texto: String?) {
    texto ?: return
    Texto(
        texto, color = Colores.Texto, estilo = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
    )
}
