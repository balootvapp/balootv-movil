package app.balootv.movil.ui.ajustes

import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import app.balootv.cerebro.textos.Frases
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.balootv.cerebro.ajustes.CuentaVinculada
import app.balootv.cerebro.ajustes.ResumenAjustes
import app.balootv.cerebro.catalogo.Portada
import app.balootv.cerebro.idioma.IdiomasEnUso
import java.time.LocalDate
import app.balootv.movil.almacenamiento.TextosAlmacenamiento
import app.balootv.movil.preferencias.CalidadDescarga
import app.balootv.movil.ui.componentes.Icono
import app.balootv.movil.ui.componentes.Iconos
import app.balootv.movil.ui.componentes.PantallaConMarco
import app.balootv.movil.ui.tema.Ancho
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.LocalDiseno
import app.balootv.movil.ui.tema.Texto

/** Lo que Ajustes pide a la navegación. */
data class AccionesAjustes(
    val onAtras: () -> Unit = {},
    /** Abre otra página: en el móvil, una pantalla nueva; en la tablet, en el panel de al lado. */
    val onAbrir: (PaginaAjustes) -> Unit = {},
    val onVincular: () -> Unit = {},
    val onVincularSimkl: () -> Unit = {},
    val onPrimerosPasos: () -> Unit = {},
    /** La pestaña Descargas (desde Almacenamiento). */
    val onDescargas: () -> Unit = {},
)

/**
 * Ajustes: una lista corta de filas con icono y resumen (la misma que Windows y la tele), y cada fila abre lo suyo.
 * En el móvil, [pagina] null es la lista y cualquier otra, su pantalla; desde 840 dp (la tablet), dos paneles: la lista
 * a la izquierda y la página a la derecha, con [pagina] (o la primera) abierta.
 */
@Composable
fun AjustesScreen(
    pagina: PaginaAjustes?,
    acciones: AccionesAjustes,
    /** En los dos paneles, la página que se eligió (se guarda fuera para no perderla al girar). */
    elegidaPanel: PaginaAjustes? = null,
    onElegirPanel: (PaginaAjustes) -> Unit = {},
) {
    if (LocalDiseno.current.ancho == Ancho.EXPANDIDO) {
        DosPaneles(elegidaPanel ?: pagina ?: PaginaAjustes.CUENTA, acciones, onElegirPanel)
        return
    }
    if (pagina == null) {
        PantallaConMarco(titulo = Frases.navegacion.ajustes, onAtras = acciones.onAtras) { margen ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(margen).padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                ListaPrincipal(elegida = null, panel = false, onElegir = acciones.onAbrir)
            }
        }
    } else if (pagina.deCarteles) {
        PantallaConMarco(titulo = pagina.titulo, onAtras = acciones.onAtras) { margen ->
            ConVistaPrevia(Modifier.padding(margen)) { Detalle(pagina, acciones, panel = false) }
        }
    } else {
        PantallaConMarco(titulo = pagina.titulo, onAtras = acciones.onAtras) { margen ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(margen).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Detalle(pagina, acciones, panel = false)
            }
        }
    }
}

/** La tablet: la lista a la izquierda y la página elegida a la derecha (como mucho unos 760 dp de ancho). */
@Composable
private fun DosPaneles(inicial: PaginaAjustes, acciones: AccionesAjustes, onElegir: (PaginaAjustes) -> Unit) {
    var elegida by rememberSaveable(inicial) { mutableStateOf(inicial) }
    val elegir: (PaginaAjustes) -> Unit = { elegida = it; onElegir(it) }
    val enPanel = acciones.copy(onAbrir = elegir)
    // Atrás, desde una página de dentro (Carteles › Tus diseños…), vuelve a la de arriba en vez de salir de Ajustes.
    BackHandler(enabled = elegida.padre != null) { elegida.padre?.let(elegir) }
    PantallaConMarco(titulo = Frases.navegacion.ajustes, onAtras = acciones.onAtras) { margen ->
        Row(Modifier.fillMaxSize().padding(margen).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.width(360.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                ListaPrincipal(elegida = elegida.raiz, panel = true, onElegir = elegir)
            }
            if (elegida.deCarteles) {
                // «Carteles» y sus páginas: el cartel grande a un lado y las opciones al otro.
                ConVistaPrevia(Modifier.weight(1f), aUnLado = true) {
                    CabeceraPanel(elegida, elegir)
                    Detalle(elegida, enPanel, panel = true)
                }
            } else
            // La página, con una sola columna de lectura: en una tablet grande no pasa de 760 dp.
            Column(
                Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
            ) {
                Column(Modifier.widthIn(max = 760.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    CabeceraPanel(elegida, elegir)
                    Detalle(elegida, enPanel, panel = true)
                }
            }
        }
    }
}

/** El título de la página del panel; en una de dentro (Quitadas, Créditos…), con la vuelta a la de arriba. */
@Composable
private fun CabeceraPanel(p: PaginaAjustes, onVolver: (PaginaAjustes) -> Unit) {
    Column {
        p.padre?.let { padre ->
            Row(
                Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = Frases.ajustes.volverA(padre.titulo)) { onVolver(padre) }
                    .padding(end = 12.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Icono(Iconos.Atras, null, color = Colores.Texto2)
                Texto(padre.titulo, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 8.dp))
            }
        }
        Texto(p.titulo, estilo = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 4.dp).semantics { heading() })
    }
}

/** Lo que va dentro de cada página. */
@Composable
private fun ColumnScope.Detalle(p: PaginaAjustes, acciones: AccionesAjustes, panel: Boolean) {
    when (p) {
        PaginaAjustes.CUENTA -> SeccionCuenta(acciones)
        PaginaAjustes.QUITADAS -> SeccionQuitadas()
        PaginaAjustes.SIN_SUBIR -> SeccionSinSubir()
        PaginaAjustes.SERVICIOS -> SeccionServicios()
        PaginaAjustes.FUENTES -> SeccionFuentes()
        PaginaAjustes.IDIOMA -> SeccionIdioma()
        PaginaAjustes.DESCARGAS -> SeccionDescargas()
        PaginaAjustes.ALMACENAMIENTO -> SeccionAlmacenamiento(acciones)
        PaginaAjustes.CATALOGO -> SeccionCatalogo(acciones)
        PaginaAjustes.FILAS_PELICULAS -> SeccionFilas(Portada.PELICULAS)
        PaginaAjustes.FILAS_SERIES -> SeccionFilas(Portada.SERIES)
        PaginaAjustes.SIN_SEGUIR -> SeccionSinSeguir(alQuedarseVacia = { if (panel) acciones.onAbrir(PaginaAjustes.CATALOGO) else acciones.onAtras() })
        PaginaAjustes.CARTELES -> SeccionCarteles(acciones)
        PaginaAjustes.CARTELES_DISENOS -> SeccionDisenosCarteles()
        PaginaAjustes.CARTELES_RETOCAR -> SeccionRetocarCarteles()
        PaginaAjustes.CARTELES_NOTAS -> SeccionNotasCarteles(acciones)
        PaginaAjustes.CARTELES_MDBLIST -> SeccionClaveMdblist()
        PaginaAjustes.CARTELES_ETIQUETAS -> SeccionEtiquetasCarteles()
        PaginaAjustes.CONFIGURACION_AVANZADA -> SeccionAvanzada(acciones)
        PaginaAjustes.FUENTES_SUBTITULOS -> SeccionFuentesSubtitulos()
        PaginaAjustes.ACERCA_DE -> SeccionAcercaDe(acciones)
        PaginaAjustes.CREDITOS -> SeccionCreditos()
    }
}

/**
 * Las nueve filas en dos grupos: lo que se conecta (cuenta, servicios, fuentes) y cómo funciona la app. Cada una con
 * su resumen, para ver de un vistazo cómo está todo; en el [panel], se abren al lado.
 */
@Composable
private fun ListaPrincipal(
    elegida: PaginaAjustes?,
    panel: Boolean,
    onElegir: (PaginaAjustes) -> Unit,
    cuenta: AjustesViewModel = hiltViewModel(),
    claves: ClavesViewModel = hiltViewModel(),
    descargas: ReproduccionAjustesViewModel = hiltViewModel(),
    preferencias: PreferenciasViewModel = hiltViewModel(),
) {
    val estado by cuenta.estado.collectAsStateWithLifecycle()
    val servicio by claves.servicio.collectAsStateWithLifecycle()
    val plantillas by claves.plantillas.collectAsStateWithLifecycle()
    val prefs by preferencias.preferencias.collectAsStateWithLifecycle()
    val prefsDescarga by descargas.preferencias.collectAsStateWithLifecycle()

    val idiomas by IdiomasEnUso.flujo.collectAsStateWithLifecycle()

    val resumen: (PaginaAjustes) -> String = { p ->
        when (p) {
            PaginaAjustes.CUENTA -> if (estado.trakt == null) Frases.fuentes.estadoComprobando else ResumenAjustes.cuenta(cuentaVinculada(estado))
            PaginaAjustes.SERVICIOS -> ResumenAjustes.servicios(servicio.activos, servicio.estados, plantillas)
            PaginaAjustes.FUENTES -> ResumenAjustes.fuentes(plantillas, servicio.activos)
            PaginaAjustes.IDIOMA -> ResumenAjustes.idioma(idiomas)
            PaginaAjustes.DESCARGAS -> ResumenAjustes.descargas(prefsDescarga.calidadDescarga == CalidadDescarga.MEJOR, prefsDescarga.soloWifi)
            PaginaAjustes.CATALOGO -> ResumenAjustes.catalogo(prefs.opcionesCatalogo(), LocalDate.now())
            PaginaAjustes.CONFIGURACION_AVANZADA -> ResumenAjustes.avanzada(valoresAvanzada(prefs, idiomas.contenido))
            // Sin cifra: los tamaños se miden al entrar, no al abrir Ajustes.
            PaginaAjustes.ALMACENAMIENTO -> TextosAlmacenamiento.RESUMEN
            else -> ResumenAjustes.acercaDe(estado.version)
        }
    }
    val fila: @Composable (PaginaAjustes) -> Unit = { p ->
        FilaAjuste(
            p.titulo, resumen(p), PaginaAjustes.icono(p), elegida = p == elegida, onClick = { onElegir(p) }, rolSeleccion = panel,
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        GrupoAjustes {
            fila(PaginaAjustes.CUENTA)
            SeparadorAjustes()
            fila(PaginaAjustes.SERVICIOS)
            SeparadorAjustes()
            fila(PaginaAjustes.FUENTES)
        }
        GrupoAjustes {
            fila(PaginaAjustes.IDIOMA)
            SeparadorAjustes()
            fila(PaginaAjustes.DESCARGAS)
            SeparadorAjustes()
            fila(PaginaAjustes.ALMACENAMIENTO)
            SeparadorAjustes()
            fila(PaginaAjustes.CATALOGO)
            SeparadorAjustes()
            fila(PaginaAjustes.CONFIGURACION_AVANZADA)
            SeparadorAjustes()
            fila(PaginaAjustes.ACERCA_DE)
        }
    }
}

/** La cuenta en uso para el resumen: SIMKL si está, si no Trakt; null sin ninguna. */
internal fun cuentaVinculada(e: EstadoAjustes): CuentaVinculada? = when {
    e.simkl is EstadoSimkl.Vinculada -> CuentaVinculada("SIMKL", e.simkl.usuario)
    e.simkl is EstadoSimkl.Caducada -> CuentaVinculada("SIMKL", e.simkl.usuario, caducada = true)
    e.trakt is EstadoTrakt.Vinculada -> CuentaVinculada("Trakt", e.trakt.usuario)
    e.trakt is EstadoTrakt.Caducada -> CuentaVinculada("Trakt", e.trakt.usuario, caducada = true)
    else -> null
}

/**
 * Un ajuste con varias opciones en una sola fila: el nombre, lo elegido a la derecha y, debajo, [ayuda] si la tiene. Al
 * tocarla se abre el menú de Material 3 pegado a la fila, por el lado del valor, sin mover la lista (hacia arriba si
 * debajo no cabe), con la elegida marcada. Con una sola opción no hay nada que elegir y la fila no se abre.
 */
@Composable
fun FilaConMenu(
    titulo: String,
    valor: String,
    icono: Int?,
    opciones: List<String>,
    elegida: Int,
    onElegir: (Int) -> Unit,
    ayuda: String? = null,
    /** Al abrir el menú (en «Carteles», el cartel grande pasa al título en el que se nota este ajuste). */
    onAbrir: (() -> Unit)? = null,
) {
    var abierto by rememberSaveable { mutableStateOf(false) }
    val hayMenu = opciones.size > 1
    // Con algo encima que no debe taparse (la vista previa de «Carteles»), la lista sube la fila hasta que el menú cabe
    // debajo y el menú no pasa del alto que hay.
    val sitio = LocalSitioDelMenu.current
    val traer = remember { BringIntoViewRequester() }
    val ambito = rememberCoroutineScope()
    val densidad = LocalDensity.current
    var medida by remember { mutableStateOf(IntSize.Zero) }
    val abrir: () -> Unit = {
        onAbrir?.invoke()
        if (sitio == null) abierto = true
        else ambito.launch {
            try {
                // Un rectángulo del alto de la lista entera: la fila sube hasta arriba, si hay lista para ello.
                traer.bringIntoView(Rect(0f, 0f, medida.width.toFloat(), with(densidad) { sitio.altoLista.toPx() }))
            } finally {
                abierto = true
            }
        }
    }
    Box(Modifier.bringIntoViewRequester(traer).onSizeChanged { medida = it }) {
        FilaAjuste(
            titulo, ayuda, icono, onClick = if (hayMenu) abrir else null, lineasResumen = 8, valorArriba = true,
            final = {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Texto(valor, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, maxLines = 1)
                    if (hayMenu) Icono(Iconos.Desplegar, null, color = Colores.Texto3)
                }
            },
        )
        // Anclado al borde derecho de la fila, bajo el valor.
        Box(Modifier.align(androidx.compose.ui.Alignment.BottomEnd).padding(end = 16.dp)) {
            val altoFila = with(densidad) { medida.height.toDp() }
            // Si el menú no cabe entero, al abrirse baja hasta la opción elegida.
            val desplazamiento = androidx.compose.foundation.rememberScrollState()
            if (sitio != null) androidx.compose.runtime.LaunchedEffect(abierto) {
                if (abierto) {
                    val hay = sitio.altoMaximo(altoFila, 0).value
                    desplazamiento.scrollTo(with(densidad) { MenuConMedia.desplazado(hay, opciones.size, elegida).dp.roundToPx() })
                }
            }
            DropdownMenu(
                expanded = abierto, onDismissRequest = { abierto = false }, scrollState = desplazamiento,
                modifier = if (sitio != null) Modifier.heightIn(max = sitio.altoMaximo(altoFila, opciones.size)) else Modifier,
            ) {
                opciones.forEachIndexed { i, texto ->
                    DropdownMenuItem(
                        text = { Texto(texto) },
                        onClick = { abierto = false; onElegir(i) },
                        trailingIcon = if (i == elegida) ({ Icono(Iconos.Hecho, Frases.ajustes.elegida, color = Colores.Texto) }) else null,
                    )
                }
            }
        }
    }
}
