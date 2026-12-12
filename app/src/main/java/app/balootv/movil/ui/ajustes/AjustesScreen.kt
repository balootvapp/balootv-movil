package app.balootv.movil.ui.ajustes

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
import app.balootv.movil.preferencias.CalidadDescarga
import app.balootv.movil.ui.componentes.Icono
import app.balootv.movil.ui.componentes.Iconos
import app.balootv.movil.ui.componentes.PantallaConMarco
import app.balootv.movil.ui.tema.Ancho
import app.balootv.movil.ui.tema.Apariencia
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
        PantallaConMarco(titulo = "Ajustes", onAtras = acciones.onAtras) { margen ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(margen).padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                ListaPrincipal(elegida = null, panel = false, onElegir = acciones.onAbrir)
            }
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
    PantallaConMarco(titulo = "Ajustes", onAtras = acciones.onAtras) { margen ->
        Row(Modifier.fillMaxSize().padding(margen).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.width(360.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                ListaPrincipal(elegida = elegida.raiz, panel = true, onElegir = elegir)
            }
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
                Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = "Volver a ${padre.titulo}") { onVolver(padre) }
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
        PaginaAjustes.DESCARGAS -> SeccionDescargas(menu = !panel)
        PaginaAjustes.CATALOGO -> SeccionCatalogo()
        PaginaAjustes.APARIENCIA -> SeccionApariencia()
        PaginaAjustes.ACERCA_DE -> SeccionAcercaDe(acciones)
        PaginaAjustes.CREDITOS -> SeccionCreditos()
    }
}

/**
 * Las siete filas en dos grupos: lo que se conecta (cuenta, servicios, fuentes) y cómo funciona y se ve la app. Cada
 * una con su resumen, para ver de un vistazo cómo está todo. En el móvil, Apariencia abre el menú de M3 sin cambiar de
 * pantalla; en el [panel], se abre al lado como las demás.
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

    val resumen: (PaginaAjustes) -> String = { p ->
        when (p) {
            PaginaAjustes.CUENTA -> if (estado.trakt == null) "Comprobando…" else ResumenAjustes.cuenta(cuentaVinculada(estado))
            PaginaAjustes.SERVICIOS -> ResumenAjustes.servicios(servicio.activos, servicio.estados)
            PaginaAjustes.FUENTES -> ResumenAjustes.fuentes(plantillas, servicio.activos)
            PaginaAjustes.DESCARGAS -> ResumenAjustes.descargas(prefsDescarga.calidadDescarga == CalidadDescarga.MEJOR, prefsDescarga.soloWifi)
            PaginaAjustes.CATALOGO -> ResumenAjustes.catalogo(prefs.generosPeliculas, prefs.generosSeries)
            PaginaAjustes.APARIENCIA -> nombreApariencia(prefs.apariencia)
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
            fila(PaginaAjustes.DESCARGAS)
            SeparadorAjustes()
            fila(PaginaAjustes.CATALOGO)
            SeparadorAjustes()
            if (panel) {
                fila(PaginaAjustes.APARIENCIA)
            } else {
                FilaConMenu(
                    PaginaAjustes.APARIENCIA.titulo, resumen(PaginaAjustes.APARIENCIA), PaginaAjustes.icono(PaginaAjustes.APARIENCIA),
                    opciones = Apariencia.entries.map { nombreApariencia(it) },
                    elegida = prefs.apariencia.ordinal,
                    onElegir = { preferencias.apariencia(Apariencia.entries[it]) },
                )
            }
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

/** Una fila con su valor que abre el menú de Material 3 con las opciones, la elegida marcada. */
@Composable
fun FilaConMenu(
    titulo: String,
    valor: String,
    icono: Int?,
    opciones: List<String>,
    elegida: Int,
    onElegir: (Int) -> Unit,
) {
    var abierto by rememberSaveable { mutableStateOf(false) }
    Box {
        FilaAjuste(titulo, valor, icono, onClick = { abierto = true }, final = { Icono(Iconos.Desplegar, null, color = Colores.Texto3) })
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            opciones.forEachIndexed { i, texto ->
                DropdownMenuItem(
                    text = { Texto(texto) },
                    onClick = { abierto = false; onElegir(i) },
                    trailingIcon = if (i == elegida) ({ Icono(Iconos.Hecho, "Elegida", color = Colores.Texto) }) else null,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
