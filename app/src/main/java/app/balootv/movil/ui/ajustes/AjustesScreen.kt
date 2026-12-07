package app.balootv.movil.ui.ajustes

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import app.balootv.movil.ui.componentes.PantallaConMarco
import app.balootv.movil.ui.componentes.translucido
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.balootv.movil.dominio.Limites
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.ui.componentes.BotonPrincipal
import app.balootv.movil.ui.componentes.BotonSecundario
import app.balootv.movil.ui.componentes.Esqueleto
import app.balootv.movil.ui.componentes.Icono
import app.balootv.movil.ui.componentes.Iconos
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Texto
import kotlinx.coroutines.delay

/** Ajustes (02 §3.6): Trakt con la cuenta y los límites, la reproducción, la apariencia y Acerca de. */
@Composable
fun AjustesScreen(
    onAtras: () -> Unit,
    onVincular: () -> Unit,
    onPrimerosPasos: () -> Unit = {},
    viewModel: AjustesViewModel = hiltViewModel(),
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    Ajustes(
        estado, onAtras, onVincular, viewModel::desvincular, viewModel::grabarRespuestas,
        cuenta = AccionesCuenta(
            onDevolver = viewModel::devolver,
            onLeerOcultas = viewModel::leerOcultas,
            onReintentar = viewModel::reintentarAparcada,
            onDescartar = viewModel::descartarAparcada,
            onAvisoVisto = viewModel::avisoVisto,
        ),
        reproduccion = { SeccionReproduccion() },
        apariencia = { SeccionApariencia() },
        avanzado = { SeccionAvanzado() },
        onPrimerosPasos = onPrimerosPasos,
    )
}

@Composable
private fun Ajustes(
    estado: EstadoAjustes,
    onAtras: () -> Unit,
    onVincular: () -> Unit,
    onDesvincular: () -> Unit,
    onGrabar: () -> Unit,
    cuenta: AccionesCuenta = AccionesCuenta(),
    reproduccion: (@Composable ColumnScope.() -> Unit)? = null,
    apariencia: (@Composable ColumnScope.() -> Unit)? = null,
    avanzado: (@Composable ColumnScope.() -> Unit)? = null,
    onPrimerosPasos: () -> Unit = {},
) {
    PantallaConMarco(titulo = "Ajustes", onAtras = onAtras) { margen ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(margen).padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            Seccion("Trakt") {
                Trakt(estado.trakt, onVincular, onDesvincular)
                estado.avisoVinculacion?.let { aviso ->
                    Texto(aviso, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
                    BotonSecundario("Entendido", cuenta.onAvisoVisto, Modifier.fillMaxWidth().padding(top = 4.dp))
                }
            }
            if (estado.aparcadas.isNotEmpty()) {
                Seccion("Sin subir a Trakt") { Aparcadas(estado.aparcadas, cuenta) }
            }
            if (estado.trakt is EstadoTrakt.Vinculada) {
                Seccion("Series ocultas") { Ocultas(estado.ocultas, cuenta) }
            }
            reproduccion?.let { Seccion("Reproducción", contenido = it) }
            apariencia?.let { Seccion("Apariencia", contenido = it) }
            avanzado?.let { Seccion("Catálogo", contenido = it) }
            Seccion("Acerca de") {
                Texto("BalooTV ${estado.version}" + if (estado.depuracion) " · depuración" else "")
                Texto(TextosAcercaDe.DESCRIPCION, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
                Texto(TextosAcercaDe.LICENCIA, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
                val enlaces = LocalUriHandler.current
                var sinNavegador by remember { mutableStateOf(false) }
                BotonSecundario(
                    "Ver el código",
                    // Sin navegador, `openUri` lanza una excepción: se dice la dirección en vez de cerrar la app.
                    { sinNavegador = runCatching { enlaces.openUri(TextosAcercaDe.CODIGO) }.isFailure },
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                )
                if (sinNavegador) {
                    Texto("No hay navegador para abrirlo. El código está en ${TextosAcercaDe.CODIGO}", color = Colores.Texto2, estilo = MaterialTheme.typography.bodySmall)
                }
                BotonSecundario("Repetir los primeros pasos", onPrimerosPasos, Modifier.fillMaxWidth().padding(top = 6.dp))
                TextosAcercaDe.CREDITOS.forEachIndexed { i, credito ->
                    Texto(
                        credito, color = Colores.Texto2, estilo = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = if (i == 1) 6.dp else if (i == 0) 10.dp else 0.dp),
                    )
                }
                // Sin sesión, Trakt respondería 401 a todo.
                if (estado.puedeGrabar && estado.trakt is EstadoTrakt.Vinculada) {
                    BotonSecundario("Guardar respuestas de Trakt para pruebas", onGrabar, Modifier.fillMaxWidth().padding(top = 6.dp))
                    estado.grabacion?.let { Texto(it, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
    }
}

@Composable
private fun Trakt(trakt: EstadoTrakt?, onVincular: () -> Unit, onDesvincular: () -> Unit) {
    when (trakt) {
        null -> {
            Esqueleto(RoundedCornerShape(Formas.Marca), Modifier.fillMaxWidth(0.5f).height(22.dp))
            Esqueleto(RoundedCornerShape(Formas.Marca), Modifier.fillMaxWidth(0.8f).height(18.dp))
        }
        EstadoTrakt.SinVincular -> {
            Texto("Sin vincular")
            Texto(
                "Vincula tu cuenta de Trakt para ver aquí lo que estás viendo y seguir donde lo dejaste.",
                color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium,
            )
            BotonPrincipal("Vincular Trakt", onVincular, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        }
        is EstadoTrakt.Caducada -> {
            Texto(trakt.usuario.ifBlank { "Trakt" }, fontWeight = FontWeight.SemiBold)
            Texto("Trakt ha cerrado la sesión. Vuelve a vincular.", color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
            BotonPrincipal("Vincular otra vez", onVincular, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        }
        is EstadoTrakt.Vinculada -> {
            Texto(trakt.usuario.ifBlank { "Vinculada" }, fontWeight = FontWeight.SemiBold)
            Texto(trakt.limites?.resumen() ?: "Límites de la cuenta sin leer", color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
            Desvincular(onDesvincular)
        }
    }
}

/** Lo que se puede hacer con las series ocultas y lo que no sube de la cuenta de Trakt. */
internal data class AccionesCuenta(
    val onDevolver: (Titulo) -> Unit = {},
    val onLeerOcultas: () -> Unit = {},
    val onReintentar: (Long) -> Unit = {},
    val onDescartar: (Long) -> Unit = {},
    val onAvisoVisto: () -> Unit = {},
)

/** Las escrituras que Trakt no ha admitido varias veces: qué eran, por qué, y reintentar o descartar. */
@Composable
private fun ColumnScope.Aparcadas(aparcadas: List<AparcadaVista>, cuenta: AccionesCuenta) {
    Texto(
        "Trakt no ha admitido esto después de varios intentos. Puedes volver a probar o descartarlo.",
        color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium,
    )
    aparcadas.forEach { a ->
        Column(Modifier.fillMaxWidth().padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Texto(a.que, fontWeight = FontWeight.SemiBold)
            Texto(a.motivo, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Con TalkBack, cada botón dice de qué es: hay uno por cada cambio.
                BotonSecundario("Reintentar", { cuenta.onReintentar(a.id) }, Modifier.weight(1f).semantics { contentDescription = "Reintentar: ${a.que}" })
                BotonSecundario("Descartar", { cuenta.onDescartar(a.id) }, Modifier.weight(1f).semantics { contentDescription = "Descartar: ${a.que}" })
            }
        }
    }
}

/** Las series ocultas en Trakt (las quitadas de Seguir viendo aquí o en otra app), cada una con «Devolver». */
@Composable
private fun ColumnScope.Ocultas(ocultas: EstadoOcultas, cuenta: AccionesCuenta) {
    val series = ocultas.series
    when {
        ocultas.error -> {
            Texto("Trakt no ha dado las series ocultas.", color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
            BotonSecundario("Reintentar", cuenta.onLeerOcultas, Modifier.fillMaxWidth().padding(top = 6.dp))
        }
        series == null -> {
            Esqueleto(RoundedCornerShape(Formas.Marca), Modifier.fillMaxWidth(0.6f).height(20.dp))
            Esqueleto(RoundedCornerShape(Formas.Marca), Modifier.fillMaxWidth(0.4f).height(20.dp))
        }
        series.isEmpty() -> Texto(
            "Ninguna. Las series que quites de Seguir viendo saldrán aquí, por si quieres devolverlas.",
            color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium,
        )
        else -> {
            Texto(
                "No salen en Seguir viendo. «Devolver» las vuelve a poner.",
                color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium,
            )
            series.forEach { serie ->
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Texto(serie.titulo + (serie.anio?.let { " ($it)" } ?: ""), modifier = Modifier.weight(1f), maxLines = 2)
                    BotonSecundario("Devolver", { cuenta.onDevolver(serie) }, Modifier.semantics { contentDescription = "Devolver ${serie.titulo}" })
                }
            }
        }
    }
}

/** Dos toques: el primero pide confirmación durante 3 s. Solo en este aparato; la cuenta de Trakt no cambia. */
@Composable
private fun Desvincular(onDesvincular: () -> Unit) {
    var confirmar by remember { mutableStateOf(false) }
    LaunchedEffect(confirmar) {
        if (confirmar) {
            delay(3_000)
            confirmar = false
        }
    }
    val modificador = Modifier.fillMaxWidth().padding(top = 6.dp)
    if (confirmar) {
        BotonPrincipal("Toca otra vez para desvincular", { confirmar = false; onDesvincular() }, modifier = modificador)
    } else {
        BotonSecundario("Desvincular", { confirmar = true }, modificador)
    }
    Texto("Solo en este aparato: tu cuenta de Trakt no cambia.", color = Colores.Texto3, estilo = MaterialTheme.typography.bodySmall)
}

/** [onClick] hace pulsable toda la tarjeta. */
@Composable
internal fun Seccion(titulo: String, onClick: (() -> Unit)? = null, contenido: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Texto(titulo, color = Colores.Texto2, estilo = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 4.dp))
        val forma = RoundedCornerShape(Formas.Tarjeta)
        val pulsable = if (onClick != null) Modifier.clip(forma).clickable(role = Role.Button, onClick = onClick) else Modifier
        Column(
            Modifier.fillMaxWidth().translucido(forma).then(pulsable).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = contenido,
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, heightDp = 720)
@Composable
private fun VistaAjustesVinculada() = TemaBalooTV {
    Ajustes(
        EstadoAjustes(
            EstadoTrakt.Vinculada("usuario", Limites(5, 250, 250, 100)), "1.1.0", true, true, null,
        ),
        {}, {}, {}, {},
    )
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, heightDp = 720)
@Composable
private fun VistaAjustesSinVincular() = TemaBalooTV {
    Ajustes(EstadoAjustes(EstadoTrakt.SinVincular, "1.1.0", false, false, null), {}, {}, {}, {})
}
