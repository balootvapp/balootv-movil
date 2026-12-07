package app.balootv.movil.ui.ajustes

import app.balootv.movil.ui.componentes.ChipFiltro
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Alignment
import androidx.compose.material3.Switch
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import app.balootv.cerebro.catalogo.TipoFila
import app.balootv.cerebro.catalogo.OpcionesAvanzadas
import app.balootv.cerebro.catalogo.ConfigCatalogo
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import app.balootv.movil.preferencias.AlmacenPreferencias
import app.balootv.movil.preferencias.Preferencias
import app.balootv.movil.ui.tema.Apariencia
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Texto
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PreferenciasViewModel @Inject constructor(private val almacen: AlmacenPreferencias) : ViewModel() {
    val preferencias: StateFlow<Preferencias> =
        almacen.preferencias.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Preferencias())

    fun apariencia(valor: Apariencia) {
        viewModelScope.launch { almacen.apariencia(valor) }
    }

    fun modoAvanzado(si: Boolean) {
        viewModelScope.launch { almacen.modoAvanzado(si) }
    }

    fun soloEstrenoDigital(si: Boolean) {
        viewModelScope.launch { almacen.soloEstrenoDigital(si) }
    }

    fun alternarGenero(tipo: TipoFila, clave: String) {
        viewModelScope.launch { almacen.alternarGenero(tipo, clave) }
    }
}

/**
 * Ajustes › Modo avanzado: apagado, el catálogo de siempre. Encendido, ocultar las películas sin estreno digital y
 * elegir qué géneros tienen fila en Películas y en Series (Buscar). Se guarda al tocar.
 */
@Composable
fun ColumnScope.SeccionAvanzado(viewModel: PreferenciasViewModel = hiltViewModel()) {
    val prefs by viewModel.preferencias.collectAsStateWithLifecycle()
    Interruptor(OpcionesAvanzadas.TITULO, prefs.modoAvanzado, viewModel::modoAvanzado)
    Texto(OpcionesAvanzadas.AYUDA, color = Colores.Texto2, estilo = MaterialTheme.typography.bodySmall)
    if (!prefs.modoAvanzado) return
    Interruptor(OpcionesAvanzadas.ESTRENO, prefs.soloEstrenoDigital, viewModel::soloEstrenoDigital, Modifier.padding(top = 12.dp))
    Texto(OpcionesAvanzadas.AYUDA_ESTRENO, color = Colores.Texto2, estilo = MaterialTheme.typography.bodySmall)
    listOf(
        Triple(TipoFila.PELICULA, OpcionesAvanzadas.GENEROS_PELICULAS, prefs.generosPeliculas),
        Triple(TipoFila.SERIE, OpcionesAvanzadas.GENEROS_SERIES, prefs.generosSeries),
    ).forEach { (tipo, titulo, guardados) ->
        val elegidos = ConfigCatalogo.generosElegidos(tipo, guardados)
        Texto(titulo, estilo = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
        if (tipo == TipoFila.PELICULA) {
            Texto(OpcionesAvanzadas.AYUDA_GENEROS, color = Colores.Texto2, estilo = MaterialTheme.typography.bodySmall)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ConfigCatalogo.generos(tipo).forEach { g ->
                ChipFiltro(OpcionesAvanzadas.nombre(g, tipo), elegido = g.clave in elegidos, onClick = { viewModel.alternarGenero(tipo, g.clave) })
            }
        }
    }
}

@Composable
private fun Interruptor(texto: String, valor: Boolean, onCambio: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.fillMaxWidth()) {
        Texto(texto, modifier = Modifier.weight(1f))
        Switch(checked = valor, onCheckedChange = onCambio)
    }
}

/** Ajustes › Apariencia: oscuro (por defecto), claro o lo que diga el sistema. */
@Composable
fun ColumnScope.SeccionApariencia(viewModel: PreferenciasViewModel = hiltViewModel()) {
    val prefs by viewModel.preferencias.collectAsStateWithLifecycle()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Apariencia.entries.forEach { opcion ->
            ChipFiltro(nombre(opcion), elegido = prefs.apariencia == opcion, onClick = { viewModel.apariencia(opcion) })
        }
    }
    Texto(
        "Oscuro es el de siempre; «Como el sistema» cambia con el modo del móvil.",
        color = Colores.Texto2, estilo = MaterialTheme.typography.bodySmall,
    )
}

private fun nombre(a: Apariencia): String = when (a) {
    Apariencia.OSCURO -> "Oscuro"
    Apariencia.CLARO -> "Claro"
    Apariencia.SISTEMA -> "Como el sistema"
}
