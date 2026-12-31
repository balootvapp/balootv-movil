package app.balootv.movil.ui.ajustes

import android.widget.Toast
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import app.balootv.cerebro.idioma.RegionEnUso
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.balootv.cerebro.carteles.EstiloCartel
import app.balootv.cerebro.carteles.OpcionesCarteles
import app.balootv.cerebro.catalogo.FilasElegidas
import app.balootv.cerebro.catalogo.Portada
import app.balootv.cerebro.catalogo.Temas
import app.balootv.cerebro.catalogo.TextosFilas
import app.balootv.cerebro.carteles.TextosCarteles
import app.balootv.cerebro.inicio.SerieSinSeguir
import app.balootv.cerebro.inicio.SeriesSinSeguir
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.ui.componentes.avisoSeguir
import app.balootv.movil.ui.componentes.Icono
import app.balootv.movil.ui.componentes.Iconos
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import java.time.LocalDate
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.balootv.cerebro.ajustes.ResumenAjustes
import app.balootv.cerebro.ajustes.TamanoDescripcion
import app.balootv.cerebro.ajustes.TamanoLetra
import app.balootv.cerebro.catalogo.ConfigCatalogo
import app.balootv.movil.preferencias.AlmacenPreferencias
import app.balootv.movil.preferencias.Preferencias
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Texto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PreferenciasViewModel @Inject constructor(private val almacen: AlmacenPreferencias) : ViewModel() {
    val preferencias: StateFlow<Preferencias> =
        almacen.preferencias.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Preferencias())

    fun soloEstrenoDigital(si: Boolean) {
        viewModelScope.launch { almacen.soloEstrenoDigital(si) }
    }

    fun ocultarVistos(si: Boolean) {
        viewModelScope.launch { almacen.ocultarVistos(si) }
    }

    fun difuminarSinVer(si: Boolean) {
        viewModelScope.launch { almacen.difuminarSinVer(si) }
    }

    fun estiloDeCarteles(e: EstiloCartel) {
        viewModelScope.launch { almacen.cambiarCarteles { it.conEstilo(e) } }
    }

    fun cambiarCarteles(cambio: (OpcionesCarteles) -> OpcionesCarteles) {
        viewModelScope.launch { almacen.cambiarCarteles { it.copy(actual = cambio(it.actual)) } }
    }

    fun cambiarDisenos(cambio: (app.balootv.cerebro.carteles.CartelesGuardados) -> app.balootv.cerebro.carteles.CartelesGuardados) {
        viewModelScope.launch { almacen.cambiarCarteles(cambio) }
    }

    fun restablecerCarteles() {
        viewModelScope.launch { almacen.cambiarCarteles { it.restablecer() } }
    }

    fun tamanoLetra(t: TamanoLetra) {
        viewModelScope.launch { almacen.tamanoLetra(t) }
    }

    fun tamanoDescripcion(t: TamanoDescripcion) {
        viewModelScope.launch { almacen.tamanoDescripcion(t) }
    }

    fun moverFila(portada: Portada, id: String, paso: Int, aLaVista: List<String>) {
        viewModelScope.launch { almacen.cambiarFilas(portada) { it.mover(ConfigCatalogo.todas(portada, RegionEnUso.actual), id, paso, aLaVista) } }
    }

    fun alternarFila(portada: Portada, id: String) {
        viewModelScope.launch { almacen.cambiarFilas(portada) { it.alternar(ConfigCatalogo.todas(portada, RegionEnUso.actual), id) } }
    }

    fun restablecerFilas(portada: Portada) {
        viewModelScope.launch { almacen.cambiarFilas(portada) { FilasElegidas() } }
    }
}

/** Las series que se han dejado de seguir, para Ajustes › Catálogo › «Series que no sigues». */
@HiltViewModel
class SinSeguirViewModel @Inject constructor(private val sinSeguir: SeriesSinSeguir) : ViewModel() {
    /** La última primero; null hasta que se leen. */
    val series: StateFlow<List<SerieSinSeguir>?> = sinSeguir.series.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _avisos = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val avisos: SharedFlow<String> = _avisos.asSharedFlow()

    fun volverASeguir(serie: SerieSinSeguir) {
        viewModelScope.launch { _avisos.emit(avisoSeguir(nombreDe(serie), seguir = true, bien = sinSeguir.poner(serie, seguir = true))) }
    }

    /** De una que solo venía de la cuenta puede no saberse el nombre. */
    fun nombreDe(serie: SerieSinSeguir): String = serie.nombre.ifBlank { Frases.ajustes.serieSinNombre(serie.tmdb) }
}

/** Ajustes › Catálogo › «Series que no sigues»: tocar una la vuelve a seguir. Sin ninguna, se vuelve a Catálogo. */
@Composable
fun ColumnScope.SeccionSinSeguir(alQuedarseVacia: () -> Unit, viewModel: SinSeguirViewModel = hiltViewModel()) {
    val series by viewModel.series.collectAsStateWithLifecycle()
    val contexto = LocalContext.current
    LaunchedEffect(viewModel) { viewModel.avisos.collect { Toast.makeText(contexto, it, Toast.LENGTH_LONG).show() } }
    LaunchedEffect(series?.isEmpty()) {
        if (series?.isEmpty() == true) {
            delay(ESPERA_SIN_NINGUNA_MS)
            alQuedarseVacia()
        }
    }
    ExplicacionAjustes(Frases.ajustes.seriesQueNoSiguesTexto)
    series?.takeIf { it.isNotEmpty() }?.let { lista ->
        GrupoAjustes {
            lista.forEachIndexed { i, s ->
                key(s.tmdb) {
                    if (i > 0) SeparadorAjustes(conIcono = false)
                    FilaAjuste(
                        viewModel.nombreDe(s), onClick = { viewModel.volverASeguir(s) },
                        final = { Texto(Frases.acciones.volverASeguir, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium) },
                    )
                }
            }
        }
    }
}

/** Lo que se queda a la vista que la última se vuelve a seguir. */
private const val ESPERA_SIN_NINGUNA_MS = 500L

/**
 * Ajustes › Catálogo: el tamaño del texto y de la descripción y, debajo, las filas de Películas y de Series, cada una
 * con cuántas aparecen hoy. Arriba, «Carteles», con el estilo puesto. «Ocultar películas sin estreno digital» está
 * en Configuración avanzada.
 */
@Composable
fun ColumnScope.SeccionCatalogo(
    acciones: AccionesAjustes,
    viewModel: PreferenciasViewModel = hiltViewModel(),
    sinSeguir: SinSeguirViewModel = hiltViewModel(),
) {
    val noSeguidas by sinSeguir.series.collectAsStateWithLifecycle()
    val prefs by viewModel.preferencias.collectAsStateWithLifecycle()
    GrupoAjustes {
        FilaAjuste(TextosCarteles.TITULO, prefs.carteles.actual.resumenEstilo, onClick = { acciones.onAbrir(PaginaAjustes.CARTELES) })
    }
    GrupoAjustes {
        val letra = prefs.tamanoLetra
        FilaConMenu(
            TamanoLetra.TITULO, letra.nombre, null, TamanoLetra.entries.map { it.nombre }, letra.ordinal,
            { viewModel.tamanoLetra(TamanoLetra.entries[it]) }, ayuda = TamanoLetra.AYUDA,
        )
        SeparadorAjustes(conIcono = false)
        // Solo los que no quedan por debajo del texto; lo elegido se conserva para cuando el texto vuelva a Normal.
        val tamanos = TamanoDescripcion.opciones(letra)
        val pintada = TamanoDescripcion.pintada(prefs.tamanoDescripcion, letra)
        FilaConMenu(
            TamanoDescripcion.TITULO, pintada.nombre, null, tamanos.map { it.nombre }, tamanos.indexOf(pintada),
            { viewModel.tamanoDescripcion(tamanos[it]) }, ayuda = TamanoDescripcion.ayuda(letra, TamanoDescripcion.AYUDA_FICHA),
        )
    }
    GrupoAjustes {
        val hoy = LocalDate.now()
        val opciones = prefs.opcionesCatalogo()
        FilaAjuste(
            TextosFilas.PELICULAS, TextosFilas.cuantas(ConfigCatalogo.filas(Portada.PELICULAS, hoy, opciones, RegionEnUso.actual).size),
            onClick = { acciones.onAbrir(PaginaAjustes.FILAS_PELICULAS) },
        )
        SeparadorAjustes(conIcono = false)
        FilaAjuste(
            TextosFilas.SERIES, TextosFilas.cuantas(ConfigCatalogo.filas(Portada.SERIES, hoy, opciones, RegionEnUso.actual).size),
            onClick = { acciones.onAbrir(PaginaAjustes.FILAS_SERIES) },
        )
        noSeguidas?.takeIf { it.isNotEmpty() }?.let {
            SeparadorAjustes(conIcono = false)
            FilaAjuste(Frases.ajustes.seriesQueNoSigues, Frases.ajustes.series(it.size), onClick = { acciones.onAbrir(PaginaAjustes.SIN_SEGUIR) })
        }
    }
}

/**
 * Ajustes › Catálogo › «Filas de Películas» o «Filas de Series»: todas las filas de la pestaña en su orden. Tocar una
 * la muestra o la esconde y las flechas de su derecha la cambian de sitio. Debajo, las temáticas, que al encenderse
 * suben a la lista, y «Restablecer», que pide un segundo toque. Se guarda al tocar.
 */
@Composable
fun ColumnScope.SeccionFilas(portada: Portada, viewModel: PreferenciasViewModel = hiltViewModel()) {
    val prefs by viewModel.preferencias.collectAsStateWithLifecycle()
    val hoy = remember { LocalDate.now() }
    val todas = ConfigCatalogo.todas(portada, RegionEnUso.actual)
    val elegidas = if (portada == Portada.SERIES) prefs.filasSeries else prefs.filasPeliculas
    // Un tema apagado en la lista se queda en ella hasta salir: si desapareciera al tocarlo, no se podría volver a marcar ahí.
    var recienApagadas by remember(portada) { mutableStateOf(emptySet<String>()) }
    var aviso by remember(portada) { mutableStateOf<String?>(null) }
    val filas = elegidas.paraOrdenar(todas, hoy, recienApagadas)
    val aLaVista = filas.map { it.id }

    ExplicacionAjustes(TextosFilas.ayuda(tactil = true))
    GrupoAjustes {
        filas.forEachIndexed { i, f ->
            key(f.id) {
                if (i > 0) SeparadorAjustes()
                FilaConOrden(
                    f.titulo, visible = elegidas.visible(f), primera = i == 0, ultima = i == filas.lastIndex,
                    onMover = { paso -> aviso = null; viewModel.moverFila(portada, f.id, paso, aLaVista) },
                    onAlternar = {
                        aviso = TextosFilas.avisoUltima(elegidas, todas, f.id, hoy)
                        if (f.tematica) recienApagadas = recienApagadas + f.id
                        viewModel.alternarFila(portada, f.id)
                    },
                )
            }
        }
    }
    AvisoFilas(aviso)
    GrupoAjustes(TextosFilas.TEMATICAS) {
        todas.filter { it.tematica }.forEachIndexed { i, f ->
            key(f.id) {
                if (i > 0) SeparadorAjustes(conIcono = false)
                FilaInterruptor(f.titulo, Temas.fechas(f), elegidas.visible(f)) {
                    aviso = TextosFilas.avisoUltima(elegidas, todas, f.id, hoy)
                    recienApagadas = recienApagadas - f.id
                    viewModel.alternarFila(portada, f.id)
                }
            }
        }
    }
    ExplicacionAjustes(TextosFilas.tematicas(tactil = true))
    DosToques(TextosFilas.RESTABLECER, TextosFilas.confirmar(tactil = true), {
        recienApagadas = emptySet()
        viewModel.restablecerFilas(portada)
        aviso = TextosFilas.RESTABLECIDAS
    })
    Texto(TextosFilas.AYUDA_RESTABLECER, color = Colores.Texto3, estilo = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 4.dp))
    if (aviso == TextosFilas.RESTABLECIDAS) AvisoFilas(aviso)
}

/** Lo que pasó al tocar una fila o al restablecer; los lectores de pantalla lo leen al cambiar. */
@Composable
private fun AvisoFilas(texto: String?) {
    texto ?: return
    Texto(
        texto, color = Colores.Texto, estilo = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/**
 * Una fila que se ordena: la marca de que se ve, su nombre y, a la derecha, subir y bajar (48 dp cada uno). Toda la
 * fila la muestra o la esconde; escondida, va apagada entera, con sus flechas, y se sigue pudiendo tocar y mover.
 */
@Composable
internal fun FilaConOrden(titulo: String, visible: Boolean, primera: Boolean, ultima: Boolean, onMover: (Int) -> Unit, onAlternar: () -> Unit) {
    FilaMarcadaConBotones(titulo, visible, Modifier.toggleable(value = visible, role = Role.Checkbox, onValueChange = { onAlternar() })) {
        BotonOrden(Frases.ajustes.subirEste(titulo), Frases.ajustes.subirUnPuesto(titulo), giro = 180f, habilitado = !primera, apagado = !visible) { onMover(-1) }
        BotonOrden(Frases.ajustes.bajarEste(titulo), Frases.ajustes.bajarUnPuesto(titulo), giro = 0f, habilitado = !ultima, apagado = !visible) { onMover(1) }
    }
}

@Composable
private fun BotonOrden(que: String, alTocar: String, giro: Float, habilitado: Boolean, apagado: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clickable(enabled = habilitado, role = Role.Button, onClickLabel = alTocar, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val color = when {
            !habilitado -> Colores.Texto3.copy(alpha = 0.35f)
            apagado -> Colores.Apagado
            else -> Colores.Texto2
        }
        Icono(Iconos.Desplegar, que, Modifier.rotate(giro), color = color)
    }
}

/** Ajustes › Acerca de: la versión, el código y los créditos («Repetir los primeros pasos», en la avanzada). */
@Composable
fun ColumnScope.SeccionAcercaDe(acciones: AccionesAjustes, viewModel: AjustesViewModel = hiltViewModel()) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val enlaces = LocalUriHandler.current
    var sinNavegador by remember { mutableStateOf(false) }
    GrupoAjustes {
        FilaAjuste(
            ResumenAjustes.acercaDe(estado.version).let { if (estado.depuracion) Frases.ajustes.enDepuracion(it) else it },
            TextosAcercaDe.DESCRIPCION,
        )
        SeparadorAjustes(conIcono = false)
        FilaAjuste(
            Frases.ajustes.verElCodigo, TextosAcercaDe.CODIGO.removePrefix("https://"),
            // Sin navegador, `openUri` lanza una excepción: se dice la dirección en vez de cerrar la app.
            onClick = { sinNavegador = runCatching { enlaces.openUri(TextosAcercaDe.CODIGO) }.isFailure },
        )
        SeparadorAjustes(conIcono = false)
        FilaAjuste(PaginaAjustes.CREDITOS.titulo, onClick = { acciones.onAbrir(PaginaAjustes.CREDITOS) })
    }
    if (sinNavegador) {
        ExplicacionAjustes(Frases.ajustes.sinNavegador(TextosAcercaDe.CODIGO))
    }
}

/** Ajustes › Acerca de › Créditos y licencias: la licencia y los avisos obligatorios de TMDB, Trakt y AniList. */
@Composable
fun ColumnScope.SeccionCreditos() {
    GrupoAjustes {
        Bloque {
            Texto(TextosAcercaDe.LICENCIA, estilo = MaterialTheme.typography.bodyLarge)
            TextosAcercaDe.CREDITOS.forEach { credito ->
                Texto(
                    credito, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        }
    }
}
