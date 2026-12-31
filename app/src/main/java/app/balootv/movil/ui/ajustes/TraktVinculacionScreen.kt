package app.balootv.movil.ui.ajustes

import app.balootv.cerebro.textos.Frases
import app.balootv.movil.ui.componentes.PantallaConMarco
import app.balootv.movil.ui.componentes.translucido
import androidx.compose.material3.MaterialTheme
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.balootv.movil.simkl.Vinculaciones
import app.balootv.movil.trakt.EstadoVinculacion
import app.balootv.movil.ui.componentes.BotonPrincipal
import app.balootv.movil.ui.componentes.Esqueleto
import app.balootv.movil.ui.componentes.Vacio
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.PaletaOscura
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Texto
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

/**
 * Vincular Trakt por código, como la tele: el código grande, «Abrir trakt.tv» en Custom Tabs y la cuenta atrás con
 * el reloj real. Cuando Trakt acepta, vuelve sola a Ajustes.
 */
@Composable
fun TraktVinculacionScreen(onAtras: () -> Unit, viewModel: TraktVinculacionViewModel = hiltViewModel()) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val otro by viewModel.otroVinculado.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.alVolver()
        onPauseOrDispose {}
    }
    Vinculacion(SERVICIO_TRAKT, estado, otro, onAtras, viewModel::otroCodigo)
}

/** Vincular SIMKL, con la misma pantalla: «Abrir simkl.com» lleva el código ya puesto. */
@Composable
fun SimklVinculacionScreen(onAtras: () -> Unit, viewModel: SimklVinculacionViewModel = hiltViewModel()) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val otro by viewModel.otroVinculado.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.alVolver()
        onPauseOrDispose {}
    }
    Vinculacion(SERVICIO_SIMKL, estado, otro, onAtras, viewModel::otroCodigo)
}

/** Lo que cambia entre servicios: el nombre, su web, y el otro, que se desvincula al vincular este. */
private data class ServicioVinculable(val nombre: String, val web: String, val otro: String)

private val SERVICIO_TRAKT = ServicioVinculable("Trakt", "trakt.tv", "SIMKL")
private val SERVICIO_SIMKL = ServicioVinculable("SIMKL", "simkl.com", "Trakt")

@Composable
private fun Vinculacion(
    servicio: ServicioVinculable,
    estado: EstadoVinculacion,
    otroVinculado: Boolean,
    onAtras: () -> Unit,
    onOtroCodigo: () -> Unit,
) {
    LaunchedEffect(estado) {
        if (estado is EstadoVinculacion.Vinculada) onAtras()
    }
    val contexto = LocalContext.current
    PantallaVinculacion(servicio, estado, otroVinculado, onAtras, onAbrir = { abrirEnCustomTab(contexto, it) }, onOtroCodigo)
}

@Composable
private fun PantallaVinculacion(
    servicio: ServicioVinculable,
    estado: EstadoVinculacion,
    otroVinculado: Boolean,
    onAtras: () -> Unit,
    onAbrir: (String) -> Unit,
    onOtroCodigo: () -> Unit,
) {
    PantallaConMarco(titulo = Frases.cuentas.vincular(servicio.nombre), onAtras = onAtras) { margen ->
        Box(Modifier.fillMaxSize().padding(margen)) {
            when (estado) {
                EstadoVinculacion.Inactiva -> Column(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                    // Pidiendo el código: el hueco de la tarjeta.
                    Esqueleto(RoundedCornerShape(Formas.Tarjeta), Modifier.fillMaxWidth().height(150.dp))
                }
                is EstadoVinculacion.Esperando -> Esperando(servicio, estado, otroVinculado, onAbrir)
                is EstadoVinculacion.Vinculada -> Vacio(Vinculaciones.textoVinculada(estado.usuario))
                is EstadoVinculacion.Error -> Vacio(estado.mensaje, Frases.cuentas.pedirOtroCodigo, onOtroCodigo)
            }
        }
    }
}

@Composable
private fun Esperando(
    servicio: ServicioVinculable,
    estado: EstadoVinculacion.Esperando,
    otroVinculado: Boolean,
    onAbrir: (String) -> Unit,
) {
    val portapapeles = LocalClipboard.current
    val alcance = rememberCoroutineScope()
    var copiado by remember(estado.codigo) { mutableStateOf(false) }
    var ahora by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            ahora = Instant.now()
            delay(1_000)
        }
    }
    val restante = Duration.between(ahora, estado.caducaEn).coerceAtLeast(Duration.ZERO)
    val web = estado.url.removePrefix("https://").removePrefix("http://")

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .translucido(RoundedCornerShape(Formas.Tarjeta))
                .clickable(role = Role.Button, onClickLabel = Frases.cuentas.copiarElCodigo) {
                    alcance.launch {
                        portapapeles.setClipEntry(ClipEntry(ClipData.newPlainText(Frases.cuentas.codigoDe(servicio.nombre), estado.codigo)))
                        copiado = true
                    }
                }
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Texto(Frases.cuentas.escribeElCodigo(web), color = Colores.Texto2, textAlign = TextAlign.Center)
            Texto(estado.codigo, estilo = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, maxLines = 1)
            Texto(
                if (copiado) Frases.cuentas.copiado else Frases.cuentas.tocaParaCopiar,
                color = Colores.Texto3, estilo = MaterialTheme.typography.bodyMedium,
            )
        }
        BotonPrincipal(Frases.cuentas.abrir(servicio.web), { onAbrir(estado.abrir) }, modifier = Modifier.fillMaxWidth())
        Texto(
            if (restante.isZero) Frases.cuentas.codigoCaducado else Frases.cuentas.caducaEn(minutosYSegundos(restante)),
            color = Colores.Texto3, estilo = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
        )
        Texto(
            Frases.cuentas.seCierraSola(servicio.nombre),
            color = Colores.Texto3, estilo = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
        )
        if (otroVinculado) {
            // Uno a la vez: lo apuntado y lo visto en el móvil se quedan.
            Texto(
                Frases.cuentas.unaALaVez(servicio.nombre, servicio.otro),
                color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            )
        }
    }
}

private fun minutosYSegundos(d: Duration): String = "%d:%02d".format(d.toMinutes(), d.seconds % 60)

private fun abrirEnCustomTab(contexto: Context, url: String) {
    val oscuro = CustomTabColorSchemeParams.Builder()
        .setToolbarColor(PaletaOscura.fondo.toArgb())
        .setNavigationBarColor(PaletaOscura.fondo.toArgb())
        .build()
    val pestana = CustomTabsIntent.Builder()
        .setColorScheme(CustomTabsIntent.COLOR_SCHEME_DARK)
        .setColorSchemeParams(CustomTabsIntent.COLOR_SCHEME_DARK, oscuro)
        .setDefaultColorSchemeParams(oscuro)
        .build()
    try {
        pestana.launchUrl(contexto, url.toUri())
    } catch (e: ActivityNotFoundException) {
        // Sin navegador no hay nada que abrir: el código sigue en pantalla para escribirlo en otro aparato.
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, heightDp = 720)
@Composable
private fun VistaEsperando() = TemaBalooTV {
    PantallaVinculacion(
        SERVICIO_SIMKL,
        EstadoVinculacion.Esperando("ABCD1234", "https://simkl.com/pin", Instant.now().plusSeconds(581), 5),
        true, {}, {}, {},
    )
}
