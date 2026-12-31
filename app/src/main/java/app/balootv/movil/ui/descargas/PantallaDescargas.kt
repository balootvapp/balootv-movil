package app.balootv.movil.ui.descargas

import app.balootv.cerebro.servicio.siglas
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.ui.componentes.rememberRetenido
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.balootv.cerebro.fuentes.Puntuado
import app.balootv.movil.descargas.Descarga
import app.balootv.movil.descargas.EstadoDescarga
import app.balootv.movil.descargas.TextosDescargas
import app.balootv.movil.reproductor.Reproducir
import app.balootv.movil.ui.componentes.Hoja
import app.balootv.movil.ui.componentes.Icono
import app.balootv.movil.ui.componentes.Iconos
import app.balootv.movil.ui.componentes.Imagen
import app.balootv.movil.ui.componentes.PantallaConMarco
import app.balootv.movil.ui.componentes.Vacio
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.Texto

private val Lado = 18.dp

/**
 * Descargas: lo bajado y lo que se está bajando, con lo que ocupa. Tocar una descargada la reproduce (sin red
 * también); deslizar a la izquierda la borra; la pulsación larga abre sus acciones (pausar, seguir, cambiar de fuente,
 * borrar). Funciona sin conexión: todo sale de la base y de la carpeta de la app.
 */
@Composable
fun PantallaDescargas(
    onHoja: (Boolean) -> Unit = {},
    viewModel: DescargasViewModel = hiltViewModel(),
) {
    val descargas by viewModel.descargas.collectAsStateWithLifecycle()
    val espacio by viewModel.espacio.collectAsStateWithLifecycle()
    val fuentes by viewModel.fuentes.collectAsStateWithLifecycle()
    val contexto = LocalContext.current
    // Por su id, para que sobreviva al giro y la hoja enseñe cómo va ahora.
    var elegidaId by rememberRetenido<String?>(null)
    val elegida = elegidaId?.let { id -> descargas?.firstOrNull { it.id == id } }
    val conHoja = elegida != null || fuentes != FuentesDescarga.Cerrado
    LaunchedEffect(conHoja) { onHoja(conHoja) }

    val ver: (Descarga) -> Unit = { d -> if (d.estado == EstadoDescarga.COMPLETA) Reproducir.abrir(contexto, d.peticion) }

    PantallaConMarco(titulo = Frases.descargas.descargas, grande = true) { margen ->
        Box(Modifier.fillMaxSize().then(if (conHoja) Modifier.clearAndSetSemantics {} else Modifier)) {
            val lista = descargas
            when {
                lista == null -> Unit
                lista.isEmpty() -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(margen),
                ) {
                    Box(Modifier.fillMaxWidth().height(480.dp)) {
                        Vacio(Frases.descargas.vacio)
                    }
                }
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = margen.calculateTopPadding() + 4.dp,
                        bottom = margen.calculateBottomPadding() + 16.dp,
                    ),
                ) {
                    espacio?.let { e ->
                        item(key = "espacio") {
                            Texto(
                                TextosDescargas.espacio(e.ocupado, e.libre),
                                color = Colores.Texto2,
                                estilo = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = Lado, vertical = 8.dp),
                            )
                        }
                    }
                    items(lista, key = { it.id }) { d ->
                        FilaDeslizable(
                            d,
                            onVer = { ver(d) },
                            onMas = { elegidaId = d.id },
                            onPausar = { viewModel.pausar(d) },
                            onReanudar = { viewModel.reanudar(d) },
                            onBorrar = { viewModel.borrar(d) },
                        )
                    }
                }
            }
        }
    }

    val actual = elegida
    Hoja(visible = actual != null, onCerrar = { elegidaId = null }) {
        if (actual != null) {
            Texto(
                listOfNotNull(actual.titulo, TextosDescargas.episodio(actual)).joinToString(" · "),
                estilo = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            if (actual.estado == EstadoDescarga.COMPLETA) Accion(Iconos.Reproducir, Frases.descargas.ver) { elegidaId = null; ver(actual) }
            if (actual.puedePausar) Accion(Iconos.Pausa, Frases.descargas.pausar) { elegidaId = null; viewModel.pausar(actual) }
            if (actual.puedeReanudar) Accion(Iconos.Descargas, Frases.descargas.seguirDescargando) { elegidaId = null; viewModel.reanudar(actual) }
            if (actual.estado != EstadoDescarga.COMPLETA) {
                Accion(Iconos.CambiarFuente, Frases.ficha.cambiarEnlace) { elegidaId = null; viewModel.buscarFuentes(actual) }
            }
            Accion(Iconos.Borrar, if (actual.estado == EstadoDescarga.COMPLETA) Frases.buscar.borrar else Frases.descargas.cancelarYBorrar) {
                elegidaId = null
                viewModel.borrar(actual)
            }
        }
    }

    val f = fuentes
    Hoja(visible = f != FuentesDescarga.Cerrado, onCerrar = viewModel::cerrarFuentes) {
        Texto(Frases.ficha.cambiarEnlace, estilo = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
        when (f) {
            is FuentesDescarga.Buscando -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            is FuentesDescarga.Fallo -> Texto(f.causa.texto, color = Colores.Texto2, modifier = Modifier.padding(vertical = 8.dp))
            is FuentesDescarga.Lista -> f.fuentes.forEach { p -> FilaFuente(p, viewModel.servicio) { viewModel.elegirFuente(f.id, p) } }
            FuentesDescarga.Cerrado -> Unit
        }
    }
}

@Composable
private fun FilaDeslizable(
    d: Descarga,
    onVer: () -> Unit,
    onMas: () -> Unit,
    onPausar: () -> Unit,
    onReanudar: () -> Unit,
    onBorrar: () -> Unit,
) {
    val estado = rememberSwipeToDismissBoxState()
    LaunchedEffect(estado.currentValue) {
        if (estado.currentValue == SwipeToDismissBoxValue.EndToStart) onBorrar()
    }
    SwipeToDismissBox(
        state = estado,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Row(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icono(Iconos.Borrar, Frases.buscar.borrar, color = MaterialTheme.colorScheme.onErrorContainer)
            }
        },
    ) {
        FilaDescarga(d, onVer, onMas, onPausar, onReanudar)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FilaDescarga(d: Descarga, onVer: () -> Unit, onMas: () -> Unit, onPausar: () -> Unit, onReanudar: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Colores.Fondo)
            .combinedClickable(onClick = { if (d.estado == EstadoDescarga.COMPLETA) onVer() else onMas() }, onLongClick = onMas)
            .padding(horizontal = Lado, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.width(56.dp).height(84.dp).clip(RoundedCornerShape(Formas.Pequeno)).background(Colores.Superficie)) {
            d.cartel?.let { Imagen(it, null, Modifier.fillMaxSize()) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Texto(d.titulo, estilo = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            TextosDescargas.episodio(d)?.let {
                Texto(it, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val error = d.estado == EstadoDescarga.FALLIDA
            Texto(
                TextosDescargas.estado(d),
                color = if (error) MaterialTheme.colorScheme.error else Colores.Texto2,
                estilo = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (d.estado == EstadoDescarga.BAJANDO || d.estado == EstadoDescarga.PAUSADA) {
                val p = d.progreso
                if (p != null) LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                else LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
            }
        }
        when {
            d.estado == EstadoDescarga.COMPLETA -> IconButton(onClick = onVer) { Icono(Iconos.Reproducir, Frases.descargas.ver) }
            d.puedePausar -> IconButton(onClick = onPausar) { Icono(Iconos.Pausa, Frases.descargas.pausar) }
            d.puedeReanudar -> IconButton(onClick = onReanudar) { Icono(Iconos.Descargas, Frases.descargas.seguirDescargando) }
        }
    }
}

@Composable
private fun Accion(icono: Int, texto: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Formas.Pequeno)).clickable(onClick = onClick).padding(vertical = 14.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icono(icono, null)
        Texto(texto, estilo = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun FilaFuente(p: Puntuado, servicio: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Formas.Pequeno)).clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 4.dp),
    ) {
        Texto(p.linea, estilo = MaterialTheme.typography.bodyLarge)
        val nombre = p.candidato.servicio?.nombre ?: servicio
        Texto(
            listOfNotNull(p.candidato.servicio?.siglas, if (p.candidato.enCache) Frases.descargas.en(nombre) else Frases.descargas.aunNoEn(nombre)).joinToString(" · "),
            color = Colores.Texto2, estilo = MaterialTheme.typography.bodySmall,
        )
    }
}
