package app.balootv.movil.ui.ajustes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.Alignment
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import app.balootv.cerebro.servicio.ClaveEnUso
import app.balootv.cerebro.servicio.CuentaServicio
import app.balootv.cerebro.servicio.EstadoServicio
import app.balootv.cerebro.servicio.Servicio
import app.balootv.cerebro.servicio.ServiciosEnUso
import app.balootv.movil.reproductor.AlmacenFuentes
import app.balootv.movil.reproductor.ClaveServicio
import app.balootv.movil.ui.componentes.BotonPrincipal
import app.balootv.movil.ui.componentes.BotonSecundario
import app.balootv.movil.ui.componentes.Campo
import app.balootv.movil.ui.componentes.Iconos
import app.balootv.movil.ui.componentes.Icono
import app.balootv.movil.ui.componentes.ChipFiltro
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Texto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Los servicios del usuario en orden (nunca sus claves) y cómo está cada uno ([estados]; falta mientras se
 * comprueba). [comprobando]: se está mirando o guardando una clave nueva; [aviso]: por qué no se guardó la última, y
 * [avisoDe] para qué servicio (si ya se ha elegido otro, no se enseña).
 */
data class EstadoServicios(
    val activos: ServiciosEnUso = ServiciosEnUso(),
    val estados: Map<Servicio, EstadoServicio> = emptyMap(),
    val comprobando: Boolean = false,
    val aviso: String? = null,
    val avisoDe: Servicio? = null,
) {
    val hay: Boolean get() = activos.vinculado
    /** El primero de la lista (TorBox si no hay ninguno): el que enseña la bienvenida. */
    val servicio: Servicio get() = activos.primero?.servicio ?: Servicio.TORBOX
    val estado: EstadoServicio? get() = estados[servicio]
    /** Las filas de Ajustes › Servicios: los activos en su orden y después los demás. */
    val filas: List<Servicio> get() = activos.orden + (Servicio.entries - activos.orden.toSet())
}

/** Los servicios, sus claves y las fuentes del usuario: lo comparten Ajustes y la bienvenida. */
@HiltViewModel
class ClavesViewModel @Inject constructor(
    private val clave: ClaveServicio,
    private val cuenta: CuentaServicio,
    private val fuentes: AlmacenFuentes,
) : ViewModel() {

    private val _servicio = MutableStateFlow(EstadoServicios(clave.actuales()))
    val servicio: StateFlow<EstadoServicios> = _servicio.asStateFlow()

    val plantillas: StateFlow<List<String>> = fuentes.plantillas

    /** Lo ya comprobado de cada clave: al reordenar no se vuelve a preguntar. Solo en memoria. */
    private val comprobados = mutableMapOf<ClaveEnUso, EstadoServicio>()

    init {
        // Atento a lo guardado: la bienvenida repetida vive lo que la actividad y debe ver lo cambiado en Ajustes.
        viewModelScope.launch { clave.servicios.collect { comprobar(it) } }
    }

    private fun comprobar(activos: ServiciosEnUso) {
        fun estados() = activos.activos.mapNotNull { a -> comprobados[a]?.let { a.servicio to it } }.toMap()
        // Sin tocar lo de una clave nueva que se esté comprobando (comprobando, aviso).
        _servicio.update { it.copy(activos = activos, estados = estados()) }
        activos.activos.filter { it !in comprobados }.forEach { a ->
            viewModelScope.launch {
                comprobados[a] = cuenta.estado(a)
                // Si mientras tanto cambió la lista, este estado se queda guardado para cuando vuelva.
                if (clave.actuales() == activos) _servicio.update { it.copy(estados = estados()) }
            }
        }
    }

    /**
     * Guarda [nueva] para [servicio] (nuevo, al final; ya puesto, en su sitio); vacía o null lo quita. TorBox, como
     * siempre: se guarda y luego se comprueba. Real-Debrid y Premiumize se comprueban antes y solo se guardan si
     * funcionan (como en la tele): [alTerminar] dice si se guardó.
     */
    fun guardarClave(servicio: Servicio, nueva: String?, alTerminar: (Boolean) -> Unit = {}) {
        // Una sola a la vez: una segunda pulsación mientras se comprueba no hace nada.
        if (_servicio.value.comprobando) return
        val limpia = nueva?.trim()?.takeIf { it.isNotEmpty() }
        val comprobar = limpia != null && servicio != Servicio.TORBOX
        // También con TorBox, aunque no se compruebe: mientras se escribe la clave, otra pulsación no la guarda dos veces.
        _servicio.update { it.copy(comprobando = true, aviso = null, avisoDe = null) }
        viewModelScope.launch {
            if (comprobar) {
                val enUso = ClaveEnUso(servicio, limpia!!)
                val estado = cuenta.estado(enUso)
                val rechazo = TextosFuentes.rechazo(servicio, estado)
                if (rechazo != null) {
                    _servicio.update { it.copy(comprobando = false, aviso = rechazo, avisoDe = servicio) }
                    alTerminar(false)
                    return@launch
                }
                comprobados[enUso] = estado
            }
            clave.guardar(servicio, limpia)
            // Aunque la clave guardada sea la misma que ya había (sin aviso de cambio), se acaba de comprobar.
            _servicio.update { it.copy(comprobando = false) }
            alTerminar(true)
        }
    }

    fun quitar(servicio: Servicio) = guardarClave(servicio, null)

    /** [servicio] un puesto arriba ([paso] = -1) o abajo (+1). */
    fun mover(servicio: Servicio, paso: Int) {
        viewModelScope.launch { clave.mover(servicio, paso) }
    }

    /** Quita el aviso de la última clave rechazada (al escribir otra). */
    fun olvidarAviso() {
        if (_servicio.value.aviso != null) _servicio.update { it.copy(aviso = null, avisoDe = null) }
    }

    fun guardarFuentes(texto: String) {
        viewModelScope.launch { fuentes.guardar(texto) }
    }
}

/**
 * La bienvenida: un servicio y su clave (los tres para elegir, el estado y, para cambiarla, un campo oculto). Sin
 * clave, o al elegir otro servicio, el campo sale ya abierto. Los demás servicios y el orden, en Ajustes
 * ([BloqueServicios]). [onBorrador] recibe lo escrito sin guardar, con su servicio (la bienvenida lo guarda al pulsar
 * «Siguiente»).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BloqueClave(
    estado: EstadoServicios, onGuardar: (Servicio, String?) -> Unit, modifier: Modifier = Modifier,
    onBorrador: (Servicio, String) -> Unit = { _, _ -> },
    guardarPrincipal: Boolean = true,
) {
    var cambiando by rememberSaveable { mutableStateOf(false) }
    var nueva by rememberSaveable { mutableStateOf("") }
    var elegido by rememberSaveable(ServiciosEnUso.escribir(estado.activos)) { mutableStateOf(estado.servicio) }
    val otro = elegido != estado.servicio
    val abierto = cambiando || !estado.hay || otro
    val vale = nueva.length >= TextosFuentes.LARGO_MINIMO && !estado.comprobando
    val guardar = { if (vale) onGuardar(elegido, nueva) }
    // Guardada (o quitada) la clave, el campo se cierra solo.
    LaunchedEffect(estado.activos) { nueva = ""; cambiando = false }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Servicio.entries.forEach { s ->
                ChipFiltro(s.nombre, elegido = elegido == s, onClick = { elegido = s; onBorrador(s, nueva) })
            }
        }
        Texto(
            if (otro && estado.hay) "Pega tu clave de ${elegido.nombre}: irá detrás de ${estado.servicio.nombre}. El orden se cambia en Ajustes."
            else TextosFuentes.clave(estado.hay, estado.servicio, estado.estado),
            color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium,
        )
        if (abierto) {
            Campo(
                nueva, { nueva = it.trim(); onBorrador(elegido, nueva) }, "Clave de ${elegido.nombre}",
                capitalizacion = KeyboardCapitalization.None, teclado = KeyboardType.Password,
                oculto = PasswordVisualTransformation(),
                onListo = { guardar() },
            )
            Texto(TextosFuentes.ayudaClave(elegido), color = Colores.Texto3, estilo = MaterialTheme.typography.bodySmall)
            when {
                estado.comprobando ->
                    Texto("Comprobando la clave con ${elegido.nombre}…", color = Colores.Texto2, estilo = MaterialTheme.typography.bodySmall)
                estado.aviso != null && estado.avisoDe == elegido ->
                    Texto(estado.aviso, color = Colores.Texto, estilo = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BotonGuardar("Guardar la clave", { guardar() }, vale, guardarPrincipal, Modifier.weight(1f))
                if (estado.hay) {
                    BotonSecundario(
                        "Cancelar",
                        { nueva = ""; cambiando = false; elegido = estado.servicio; onBorrador(estado.servicio, "") },
                        Modifier.weight(1f),
                    )
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BotonSecundario("Cambiar la clave", { cambiando = true }, Modifier.weight(1f))
                BotonSecundario("Quitarla", { onGuardar(estado.servicio, null) }, Modifier.weight(1f))
            }
        }
    }
}

/**
 * Ajustes › Servicios: el orden en una frase y los tres servicios, primero los activos en su orden. Cada
 * uno con su estado y, según esté, pegar la clave, cambiarla, quitarlo o moverlo un puesto. Solo un campo abierto a la
 * vez; guardada o quitada la clave, se cierra.
 */
@Composable
fun BloqueServicios(
    estado: EstadoServicios,
    /** Guarda (o quita, con null) la clave de un servicio; llama a `alGuardar` si se guardó. */
    onGuardar: (Servicio, String?, alGuardar: () -> Unit) -> Unit,
    onMover: (Servicio, Int) -> Unit,
    modifier: Modifier = Modifier,
    onEscribir: () -> Unit = {},
) {
    var abierto by rememberSaveable { mutableStateOf<Servicio?>(null) }
    var nueva by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(estado.activos) { nueva = ""; abierto = null }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Texto(TextosFuentes.resumenServicios(estado.activos), color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
            if (estado.activos.activos.size > 1) {
                Texto(TextosFuentes.AYUDA_ORDEN, color = Colores.Texto3, estilo = MaterialTheme.typography.bodySmall)
            }
        }
        estado.filas.forEach { s ->
            FilaServicio(
                s, estado, abierto == s, nueva,
                onAbrir = { abierto = s; nueva = ""; onEscribir() },
                onCerrar = { abierto = null; nueva = ""; onEscribir() },
                onEscribir = { nueva = it.trim(); onEscribir() },
                onGuardar = { servicio, c -> onGuardar(servicio, c) { abierto = null; nueva = "" } }, onMover = onMover,
            )
        }
    }
}

@Composable
private fun FilaServicio(
    s: Servicio, estado: EstadoServicios, abierto: Boolean, nueva: String,
    onAbrir: () -> Unit, onCerrar: () -> Unit, onEscribir: (String) -> Unit,
    onGuardar: (Servicio, String?) -> Unit, onMover: (Servicio, Int) -> Unit,
) {
    val puesto = estado.activos.puesto(s)
    val activo = puesto != null
    val vale = nueva.length >= TextosFuentes.LARGO_MINIMO && !estado.comprobando
    val guardar = { if (vale) onGuardar(s, nueva) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Texto(if (puesto != null) "${puesto + 1}.º · ${s.nombre}" else s.nombre, estilo = MaterialTheme.typography.bodyLarge)
                Texto(
                    TextosFuentes.estado(activo, estado.estados[s]),
                    color = if (activo) Colores.Texto2 else Colores.Texto3, estilo = MaterialTheme.typography.bodySmall,
                )
            }
            if (activo && estado.activos.activos.size > 1) {
                IconButton(onClick = { onMover(s, -1) }, enabled = puesto != 0) {
                    Icono(Iconos.Desplegar, "Subir ${s.nombre}", Modifier.rotate(180f), color = LocalContentColor.current)
                }
                IconButton(onClick = { onMover(s, 1) }, enabled = puesto != estado.activos.activos.lastIndex) {
                    Icono(Iconos.Desplegar, "Bajar ${s.nombre}", color = LocalContentColor.current)
                }
            }
        }
        TextosFuentes.ayudaEstado(s, estado.estados[s])?.takeIf { activo }?.let {
            Texto(it, color = Colores.Texto, estilo = MaterialTheme.typography.bodySmall)
        }
        if (abierto) {
            Campo(
                nueva, onEscribir, "Clave de ${s.nombre}",
                capitalizacion = KeyboardCapitalization.None, teclado = KeyboardType.Password,
                oculto = PasswordVisualTransformation(),
                onListo = { guardar() },
            )
            Texto(TextosFuentes.ayudaClave(s), color = Colores.Texto3, estilo = MaterialTheme.typography.bodySmall)
            when {
                estado.comprobando ->
                    Texto("Comprobando la clave con ${s.nombre}…", color = Colores.Texto2, estilo = MaterialTheme.typography.bodySmall)
                estado.aviso != null && estado.avisoDe == s ->
                    Texto(estado.aviso, color = Colores.Texto, estilo = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BotonPrincipal("Guardar la clave", { guardar() }, habilitado = vale, modifier = Modifier.weight(1f))
                BotonSecundario("Cancelar", onCerrar, Modifier.weight(1f))
            }
        } else if (activo) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BotonSecundario("Cambiar la clave", onAbrir, Modifier.weight(1f))
                BotonSecundario("Quitar", { onGuardar(s, null) }, Modifier.weight(1f), habilitado = !estado.comprobando)
            }
        } else {
            BotonSecundario("Pegar la clave", onAbrir, habilitado = !estado.comprobando)
        }
    }
}

/**
 * Las fuentes: cuántas hay y, para cambiarlas, el texto con todas (una por línea), con los avisos de lo que no vale
 * antes de guardar. Sin fuentes, el campo sale ya abierto.
 */
@Composable
fun BloqueFuentes(
    plantillas: List<String>, servicio: EstadoServicios, onGuardar: (String) -> Unit, modifier: Modifier = Modifier,
    onBorrador: (String) -> Unit = {},
    guardarPrincipal: Boolean = true,
) {
    var editando by rememberSaveable { mutableStateOf(false) }
    var texto by rememberSaveable(plantillas) { mutableStateOf(plantillas.joinToString("\n")) }
    val abierto = editando || plantillas.isEmpty()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Texto(TextosFuentes.resumen(plantillas, servicio.activos), color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
        if (abierto) {
            Texto(TextosFuentes.AYUDA_FUENTES, color = Colores.Texto3, estilo = MaterialTheme.typography.bodySmall)
            Campo(
                texto, { texto = it; onBorrador(it) }, TextosFuentes.SUGERENCIA_FUENTES,
                capitalizacion = KeyboardCapitalization.None, teclado = KeyboardType.Uri, lineas = 4,
            )
            TextosFuentes.avisos(texto, servicio.activos).forEach {
                Texto(it, color = Colores.Texto, estilo = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BotonGuardar(
                    "Guardar las fuentes", { onGuardar(texto); editando = false },
                    texto.trim() != plantillas.joinToString("\n"), guardarPrincipal, Modifier.weight(1f),
                )
                if (plantillas.isNotEmpty()) BotonSecundario("Cancelar", { texto = plantillas.joinToString("\n"); editando = false; onBorrador(texto) }, Modifier.weight(1f))
            }
        } else {
            BotonSecundario("Cambiar las fuentes", { editando = true })
        }
    }
}

/** «Guardar»: la acción principal en Ajustes; en la bienvenida, secundaria (allí la principal es «Siguiente»). */
@Composable
private fun BotonGuardar(texto: String, onClick: () -> Unit, habilitado: Boolean, principal: Boolean, modifier: Modifier) {
    if (principal) BotonPrincipal(texto, onClick, habilitado = habilitado, modifier = modifier)
    else BotonSecundario(texto, onClick, modifier, habilitado = habilitado)
}
