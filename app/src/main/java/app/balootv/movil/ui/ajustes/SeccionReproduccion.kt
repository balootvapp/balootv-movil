package app.balootv.movil.ui.ajustes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import app.balootv.movil.descargas.RepositorioDescargas
import app.balootv.movil.descargas.TextosDescargas
import app.balootv.movil.preferencias.AlmacenPreferencias
import app.balootv.movil.preferencias.CalidadDescarga
import app.balootv.movil.preferencias.Preferencias
import app.balootv.movil.ui.componentes.ChipFiltro
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Texto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ReproduccionAjustesViewModel @Inject constructor(
    private val almacen: AlmacenPreferencias,
    private val descargas: RepositorioDescargas,
) : ViewModel() {

    /** Lo que ocupan las descargas, para la línea de «Descargas». */
    val ocupado: StateFlow<Long?> = descargas.descargas
        .map { withContext(Dispatchers.IO) { descargas.ocupado() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val preferencias: StateFlow<Preferencias> =
        almacen.preferencias.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Preferencias())

    fun calidad(c: CalidadDescarga) {
        viewModelScope.launch { almacen.calidadDescarga(c) }
    }

    fun soloWifi(si: Boolean) {
        viewModelScope.launch {
            almacen.soloWifi(si)
            // Lo que esperaba wifi (o bajaba con datos) se vuelve a programar con la condición nueva.
            descargas.seguirSiHace(reemplazar = true)
        }
    }
}

/** Ajustes › Reproducción: los servicios con su clave y su orden, las fuentes y cómo se descarga. */
@Composable
fun ColumnScope.SeccionReproduccion(
    viewModel: ReproduccionAjustesViewModel = hiltViewModel(),
    claves: ClavesViewModel = hiltViewModel(),
) {
    val servicio by claves.servicio.collectAsStateWithLifecycle()
    val plantillas by claves.plantillas.collectAsStateWithLifecycle()
    val prefs by viewModel.preferencias.collectAsStateWithLifecycle()
    val ocupado by viewModel.ocupado.collectAsStateWithLifecycle()

    Texto("Servicios", estilo = MaterialTheme.typography.titleMedium)
    BloqueServicios(
        servicio, { s, c, alGuardar -> claves.guardarClave(s, c) { if (it) alGuardar() } }, claves::mover,
        onEscribir = claves::olvidarAviso,
    )

    Texto("Fuentes", estilo = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
    BloqueFuentes(plantillas, servicio, claves::guardarFuentes)

    Texto("Calidad de descarga", estilo = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ChipFiltro("1080p", elegido = prefs.calidadDescarga == CalidadDescarga.HD, onClick = { viewModel.calidad(CalidadDescarga.HD) })
        ChipFiltro("La mejor", elegido = prefs.calidadDescarga == CalidadDescarga.MEJOR, onClick = { viewModel.calidad(CalidadDescarga.MEJOR) })
    }
    Texto(
        "1080p ocupa mucho menos y en el móvil se ve igual; «La mejor» puede bajar 4K de 20 GB o más.",
        color = Colores.Texto2, estilo = MaterialTheme.typography.bodySmall,
    )
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Texto("Descargar solo con wifi", modifier = Modifier.weight(1f))
        Switch(checked = prefs.soloWifi, onCheckedChange = viewModel::soloWifi)
    }
    ocupado?.takeIf { it > 0 }?.let {
        Texto("Las descargas ocupan ${TextosDescargas.tamano(it)}.", color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
    }
}
