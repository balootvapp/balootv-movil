package app.balootv.movil.ui.ajustes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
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
import app.balootv.movil.ui.componentes.ChipFiltro
import app.balootv.movil.ui.componentes.DialogoConfirmar
import app.balootv.movil.ui.componentes.Pregunta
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
    /**
     * Lo escrito y sin guardar en los campos (las fuentes, las claves) y qué editor está abierto ([recordarEn]). Va
     * con el modelo, que en Ajustes comparten la lista y cada página: así sobrevive al giro, al paso de uno a dos
     * paneles de la tablet y, en el estado guardado de la pantalla, a que el sistema cierre la app. Nunca en disco aparte.
     */
    val borradores: SavedStateHandle,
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
     * siempre: se guarda y luego se comprueba. Los demás se comprueban antes y solo se guardan si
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
 * La bienvenida: un servicio y su clave (todos para elegir, el estado y, para cambiarla, un campo oculto). Sin
 * clave, o al elegir otro servicio, el campo sale ya abierto. Los demás servicios y el orden, en Ajustes
 * ([BloqueServicios]). [onBorrador] recibe lo escrito sin guardar, con su servicio (la bienvenida lo guarda al pulsar
 * «Siguiente»).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BloqueClave(
    estado: EstadoServicios, onGuardar: (Servicio, String?) -> Unit, borradores: SavedStateHandle, modifier: Modifier = Modifier,
    onBorrador: (Servicio, String) -> Unit = { _, _ -> },
    guardarPrincipal: Boolean = true,
) {
    var cambiando by recordarEn(borradores, "clave.cambiando", false)
    var nueva by recordarEn(borradores, "clave.nueva", "")
    var elegido by recordarEn(borradores, "clave.servicio", estado.servicio)
    val otro = elegido != estado.servicio
    val abierto = cambiando || !estado.hay || otro
    val vale = nueva.length >= TextosFuentes.LARGO_MINIMO && !estado.comprobando
    val guardar = { if (vale) onGuardar(elegido, nueva) }
    // Guardada (o quitada) la clave, el campo se cierra solo.
    AlCambiarServicios(estado.activos) { nueva = ""; cambiando = false; elegido = estado.servicio }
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
            val corta = TextosFuentes.claveCorta(nueva)
            when {
                // Por qué «Guardar la clave» sigue apagado.
                corta != null -> Texto(corta, color = Colores.Texto2, estilo = MaterialTheme.typography.bodySmall)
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
 * Las fuentes: cuántas hay y, para cambiarlas, el texto con todas (una por línea), con los avisos de lo que no vale
 * antes de guardar. Sin fuentes, el campo sale ya abierto.
 */
@Composable
fun BloqueFuentes(
    plantillas: List<String>, servicio: EstadoServicios, onGuardar: (String) -> Unit, borradores: SavedStateHandle,
    modifier: Modifier = Modifier,
    onBorrador: (String) -> Unit = {},
    guardarPrincipal: Boolean = true,
) {
    var editando by recordarEn(borradores, "fuentes.editando", false)
    // Lo escrito sin guardar; null, sin tocar (se ve lo guardado). Aguanta aunque lo guardado tarde en leerse al volver.
    var borrador by recordarEn<String?>(borradores, "fuentes.borrador", null)
    var preguntar by recordarEn(borradores, "fuentes.preguntar", false)
    val guardado = plantillas.joinToString("\n")
    val texto = borrador ?: guardado
    val abierto = editando || plantillas.isEmpty()
    val cambiado = texto.trim() != guardado
    val cerrar = { borrador = null; editando = false; onBorrador(guardado) }
    // Atrás cierra solo el editor; con algo escrito sin guardar, antes pregunta.
    BackHandler(enabled = editando || (abierto && cambiado)) { if (cambiado) preguntar = true else cerrar() }
    if (preguntar) {
        DialogoConfirmar(PreguntaDescartarFuentes, onSi = { preguntar = false; cerrar() }, onNo = { preguntar = false })
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Texto(TextosFuentes.resumen(plantillas, servicio.activos), color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
        if (abierto) {
            Texto(TextosFuentes.AYUDA_FUENTES, color = Colores.Texto3, estilo = MaterialTheme.typography.bodySmall)
            Campo(
                texto, { borrador = it; onBorrador(it) }, TextosFuentes.SUGERENCIA_FUENTES,
                capitalizacion = KeyboardCapitalization.None, teclado = KeyboardType.Uri, lineas = 4,
            )
            TextosFuentes.avisos(texto, servicio.activos).forEach {
                Texto(it, color = Colores.Texto, estilo = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BotonGuardar(
                    "Guardar las fuentes", { onGuardar(texto); borrador = null; editando = false },
                    cambiado, guardarPrincipal, Modifier.weight(1f),
                )
                if (plantillas.isNotEmpty()) BotonSecundario("Cancelar", cerrar, Modifier.weight(1f))
            }
        } else {
            // Lo guardado que no se usará (una línea que no es una dirección) se sigue diciendo, no solo al escribirlo.
            TextosFuentes.avisos(plantillas.joinToString("\n"), servicio.activos).forEach {
                Texto(it, color = Colores.Texto, estilo = MaterialTheme.typography.bodySmall)
            }
            BotonSecundario("Cambiar las fuentes", { editando = true })
        }
    }
}

/**
 * Un estado de la pantalla que se guarda también en [borradores] con [clave]: al volver a componerse (otro panel, la
 * pantalla recreada) empieza con lo que había. Lo que se lee al escribir es el estado de Compose, sin esperas.
 */
@Composable
internal fun <T> recordarEn(borradores: SavedStateHandle, clave: String, inicial: T): MutableState<T> =
    remember(borradores, clave) {
        @Suppress("UNCHECKED_CAST")
        Espejo(mutableStateOf(if (borradores.contains(clave)) borradores.get<T>(clave) as T else inicial)) { borradores[clave] = it }
    }

private class Espejo<T>(private val dentro: MutableState<T>, private val alCambiar: (T) -> Unit) : MutableState<T> {
    override var value: T
        get() = dentro.value
        set(v) {
            dentro.value = v
            alCambiar(v)
        }

    override fun component1(): T = value
    override fun component2(): (T) -> Unit = { value = it }
}

/**
 * [alCambiar] cuando cambian de verdad los servicios con clave (se guardó o quitó una): no al volver a crearse la
 * pantalla (un giro) ni cuando, tras cerrar el sistema la app, aún se está leyendo lo guardado y no hay ninguno.
 * Se recuerda solo una huella de la lista, nunca las claves.
 */
@Composable
internal fun AlCambiarServicios(activos: ServiciosEnUso, alCambiar: () -> Unit) {
    val huella = activos.activos.hashCode()
    var vista by rememberSaveable { mutableIntStateOf(huella) }
    val accion by rememberUpdatedState(alCambiar)
    LaunchedEffect(huella) {
        if (huella == vista || !activos.vinculado) return@LaunchedEffect
        vista = huella
        accion()
    }
}

/** «Guardar»: la acción principal en Ajustes; en la bienvenida, secundaria (allí la principal es «Siguiente»). */
@Composable
private fun BotonGuardar(texto: String, onClick: () -> Unit, habilitado: Boolean, principal: Boolean, modifier: Modifier) {
    if (principal) BotonPrincipal(texto, onClick, habilitado = habilitado, modifier = modifier)
    else BotonSecundario(texto, onClick, modifier, habilitado = habilitado)
}

/** Atrás en el editor de fuentes con algo escrito sin guardar. */
private val PreguntaDescartarFuentes = Pregunta(
    "¿Descartar los cambios?",
    "Lo que has escrito en las fuentes no se ha guardado.",
    "Descartar",
)
