package app.balootv.movil.ui.ajustes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import dagger.hilt.android.lifecycle.HiltViewModel
import app.balootv.cerebro.addons.FilaFuentePegada
import app.balootv.cerebro.addons.FuentesPegadas
import app.balootv.cerebro.addons.NombreGuardado
import app.balootv.cerebro.fuentes.NombresPropios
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
import app.balootv.movil.ui.componentes.Hoja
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
    val aviso: Escrito? = null,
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
                if (TextosFuentes.rechazo(servicio, estado) != null) {
                    _servicio.update { it.copy(comprobando = false, aviso = Escrito { TextosFuentes.rechazo(servicio, estado).orEmpty() }, avisoDe = servicio) }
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

    /** El nombre de cada fuente (el de su manifiesto y el propio), por su dirección. */
    val nombres: StateFlow<Map<String, NombreGuardado>> = fuentes.nombres

    /** Añade las direcciones de [texto], una por línea, al final de la lista. */
    fun anadirFuentes(texto: String) {
        viewModelScope.launch { fuentes.anadir(texto) }
    }

    /** Quita la fuente entera: deja de usarse con todos sus servicios y se olvida su nombre. */
    fun quitarFuente(plantilla: String) {
        viewModelScope.launch { fuentes.quitar(plantilla) }
    }

    fun nombrarFuente(plantilla: String, escrito: String, original: String) {
        viewModelScope.launch { fuentes.nombrar(plantilla, escrito, original) }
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
            if (otro && estado.hay) Frases.fuentes.pegaOtraClave(elegido.nombre, estado.servicio.nombre)
            else TextosFuentes.clave(estado.hay, estado.servicio, estado.estado),
            color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium,
        )
        if (abierto) {
            Campo(
                nueva, { nueva = it.trim(); onBorrador(elegido, nueva) }, Frases.fuentes.claveDe(elegido.nombre),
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
                    Texto(Frases.fuentes.comprobandoClaveDe(elegido.nombre), color = Colores.Texto2, estilo = MaterialTheme.typography.bodySmall)
                estado.aviso != null && estado.avisoDe == elegido ->
                    Texto(estado.aviso.texto, color = Colores.Texto, estilo = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BotonGuardar(Frases.fuentes.guardarLaClave, { guardar() }, vale, guardarPrincipal, Modifier.weight(1f))
                if (estado.hay) {
                    BotonSecundario(
                        Frases.navegacion.cancelar,
                        { nueva = ""; cambiando = false; elegido = estado.servicio; onBorrador(estado.servicio, "") },
                        Modifier.weight(1f),
                    )
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BotonSecundario(Frases.ajustes.cambiarLaClave, { cambiando = true }, Modifier.weight(1f))
                BotonSecundario(Frases.fuentes.quitarla, { onGuardar(estado.servicio, null) }, Modifier.weight(1f))
            }
        }
    }
}

/**
 * Las fuentes, como lista: una fila por dirección pegada (nunca la dirección, que puede llevar una clave), con su
 * nombre y para qué servicios vale. Al tocar una, su hoja con «Cambiar nombre» y «Quitar» en dos toques, que la quita
 * entera. Debajo, el campo para pegar una dirección o varias. Lo usan Ajustes y la bienvenida.
 */
@Composable
fun BloqueFuentes(
    plantillas: List<String>, nombres: Map<String, NombreGuardado>, servicio: EstadoServicios,
    onAnadir: (String) -> Unit, onQuitar: (String) -> Unit, onNombrar: (plantilla: String, escrito: String, original: String) -> Unit,
    borradores: SavedStateHandle,
    modifier: Modifier = Modifier,
    onBorrador: (String) -> Unit = {},
    guardarPrincipal: Boolean = true,
) {
    // Lo escrito en «Añadir» y aún sin añadir.
    var borrador by recordarEn(borradores, "fuentes.anadir", "")
    // El puesto de la fuente con la hoja abierta; null, ninguna.
    var abierta by recordarEn<Int?>(borradores, "fuentes.hoja", null)
    val filas = FuentesPegadas.filas(plantillas, servicio.activos, nombres)
    val elegida = abierta?.let { filas.getOrNull(it) }
    val vale = FuentesPegadas.hayQueAnadir(plantillas, borrador)
    val anadir = { if (vale) { onAnadir(borrador); borrador = ""; onBorrador("") } }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        if (filas.isEmpty()) {
            Texto(TextosFuentes.resumen(0), color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 4.dp))
        } else {
            GrupoAjustes {
                filas.forEachIndexed { i, f ->
                    if (i > 0) SeparadorAjustes(conIcono = false)
                    FilaAjuste(f.nombre, f.papel, onClick = { abierta = i })
                }
            }
        }
        GrupoAjustes(FuentesPegadas.ANADIR) {
            Bloque {
                Campo(
                    borrador, { borrador = it; onBorrador(it) }, TextosFuentes.SUGERENCIA_FUENTES,
                    capitalizacion = KeyboardCapitalization.None, teclado = KeyboardType.Uri, lineas = 3,
                )
                Texto(FuentesPegadas.AYUDA_ANADIR, color = Colores.Texto3, estilo = MaterialTheme.typography.bodySmall)
                TextosFuentes.avisos(borrador, servicio.activos).forEach {
                    Texto(it, color = Colores.Texto, estilo = MaterialTheme.typography.bodySmall)
                }
                BotonGuardar(FuentesPegadas.ANADIR, { anadir() }, vale, guardarPrincipal, Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        }
    }
    Hoja(visible = elegida != null, onCerrar = { abierta = null }) {
        // Mientras baja al cerrarse, la hoja sigue enseñando la última.
        var ultima by remember { mutableStateOf<FilaFuentePegada?>(null) }
        if (elegida != null) ultima = elegida
        ultima?.let { f ->
            Texto(f.nombre, estilo = MaterialTheme.typography.titleLarge)
            Texto(f.papel, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
            CambiarNombre(f.nombre, f.nombreOriginal, clave = f.plantilla) { onNombrar(f.plantilla, it, f.nombreOriginal) }
            DosToques(FuentesPegadas.QUITAR, Frases.ajustes.otraVezParaQuitarla(tactil = true), { onQuitar(f.plantilla); abierta = null })
        }
    }
}

/**
 * «Cambiar nombre» en la hoja de una fuente: el botón abre el campo con el nombre de ahora; el de guardar dice
 * «Guardar» o, con el campo vacío o con el nombre de la fuente, «Volver a «original»». Hasta 24 caracteres.
 */
@Composable
internal fun ColumnScope.CambiarNombre(nombre: String, original: String, clave: String, onGuardar: (String) -> Unit) {
    var editando by rememberSaveable(clave) { mutableStateOf(false) }
    var escrito by rememberSaveable(clave) { mutableStateOf(nombre) }
    if (!editando) {
        BotonSecundario(NombresPropios.CAMBIAR, { escrito = nombre; editando = true }, Modifier.fillMaxWidth().padding(top = 8.dp))
        return
    }
    val guardar = { onGuardar(escrito); editando = false }
    Campo(
        escrito, { escrito = it.take(NombresPropios.MAXIMO) }, original,
        modifier = Modifier.padding(top = 8.dp), capitalizacion = KeyboardCapitalization.Sentences, onListo = { guardar() },
    )
    Texto(
        Frases.fuentes.cambiaElNombre(NombresPropios.MAXIMO),
        color = Colores.Texto3, estilo = MaterialTheme.typography.bodySmall,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BotonPrincipal(NombresPropios.boton(escrito, original), { guardar() }, modifier = Modifier.weight(1f))
        BotonSecundario(Frases.navegacion.cancelar, { editando = false }, Modifier.weight(1f))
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
