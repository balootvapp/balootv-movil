package app.balootv.movil.ui.ajustes

import app.balootv.movil.ui.componentes.ChipFiltro
import androidx.compose.foundation.layout.Arrangement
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
