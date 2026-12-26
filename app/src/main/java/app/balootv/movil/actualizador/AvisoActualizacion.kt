package app.balootv.movil.actualizador

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import app.balootv.movil.ui.componentes.BotonPrincipal
import app.balootv.movil.ui.componentes.BotonSecundario
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.LocalPaleta
import app.balootv.movil.ui.tema.Texto
import app.balootv.cerebro.novedades.LISTA_COMPLETA
import app.balootv.cerebro.novedades.lineasDeNotas
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ActualizacionViewModel @Inject constructor(private val actualizador: Actualizador) : ViewModel() {
    val estado: StateFlow<EstadoActualizacion> = actualizador.estado

    /** Una vez por arranque de la app (el actualizador vive lo que ella), no cada vez que se vuelve al Inicio. */
    fun comprobar() = viewModelScope.launch {
        if (!actualizador.activo || actualizador.mirado) return@launch
        actualizador.mirado = true
        val a = actualizador.comprobar() ?: return@launch
        if (actualizador.quedoPendiente(a)) actualizador.actualizar(a)
    }

    /** Al volver de los ajustes del sistema con el permiso ya dado, la instalación sigue sola. */
    fun alVolver() = viewModelScope.launch { actualizador.alVolver() }

    fun actualizar(a: Actualizacion) = viewModelScope.launch { actualizador.actualizar(a) }
    fun aplazar(a: Actualizacion) = viewModelScope.launch { actualizador.aplazar(a) }

    fun abrirPermiso(context: Context) {
        runCatching { context.startActivity(actualizador.ajustesDelPermiso()) }
    }
}

const val PERMISO_INSTALAR = "Para instalarla, BalooTV necesita permiso para instalar apps. Se abre el ajuste: activa " +
    "«Permitir de esta fuente» y vuelve. La instalación sigue sola."

/**
 * El aviso de versión nueva en el Inicio: una tarjeta con «Actualizar» y «Ahora no». Busca al abrir la app; «Ahora
 * no» calla esa versión unos días. Nunca sale en el reproductor.
 */
@Composable
fun AvisoActualizacion(modifier: Modifier = Modifier, viewModel: ActualizacionViewModel = hiltViewModel()) {
    LaunchedEffect(Unit) { viewModel.comprobar() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.alVolver() }
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    if (estado == EstadoActualizacion.Nada) return
    val context = LocalContext.current
    val forma = RoundedCornerShape(Formas.Tarjeta)
    Column(
        modifier.widthIn(max = 520.dp).fillMaxWidth()
            .background(Colores.SuperficieAlta, forma)
            .border(BorderStroke(1.dp, LocalPaleta.current.borde), forma)
            .padding(18.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (val e = estado) {
            is EstadoActualizacion.Disponible -> {
                Texto("BalooTV ${e.a.version} disponible", estilo = MaterialTheme.typography.titleMedium)
                Notas(e.a.notas)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BotonPrincipal("Actualizar", { viewModel.actualizar(e.a) }, modifier = Modifier.weight(1f))
                    BotonSecundario("Ahora no", { viewModel.aplazar(e.a) }, Modifier.weight(1f))
                }
            }
            is EstadoActualizacion.Bajando -> {
                val pct = e.progreso?.let { " · ${(it * 100).toInt()} %" }.orEmpty()
                Texto("Descargando BalooTV ${e.a.version}$pct", estilo = MaterialTheme.typography.titleMedium)
                val p = e.progreso
                if (p != null) LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                else LinearProgressIndicator(Modifier.fillMaxWidth())
                Texto("Puedes seguir usando la app. Al terminar, Android pide confirmar la instalación.", color = Colores.Texto2, estilo = MaterialTheme.typography.bodySmall)
            }
            is EstadoActualizacion.FaltaPermiso -> {
                Texto("Permiso necesario", estilo = MaterialTheme.typography.titleMedium)
                Texto(PERMISO_INSTALAR, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BotonPrincipal("Abrir el ajuste", { viewModel.abrirPermiso(context) }, modifier = Modifier.weight(1f))
                    BotonSecundario("Ahora no", { viewModel.aplazar(e.a) }, Modifier.weight(1f))
                }
            }
            is EstadoActualizacion.Fallo -> {
                Texto(e.motivo, estilo = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BotonPrincipal("Reintentar", { viewModel.actualizar(e.a) }, modifier = Modifier.weight(1f))
                    BotonSecundario("Ahora no", { viewModel.aplazar(e.a) }, Modifier.weight(1f))
                }
            }
            EstadoActualizacion.Nada -> Unit
        }
    }
}

/** Las tres primeras cosas de las notas y dónde está la lista entera. */
@Composable
private fun Notas(notas: String) {
    val lineas = lineasDeNotas(notas).ifEmpty { return }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        lineas.forEach { Texto(if (lineas.size > 1) "· $it" else it, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, maxLines = 2) }
        Texto(LISTA_COMPLETA, color = Colores.Texto3, estilo = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp))
    }
}
