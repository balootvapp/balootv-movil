package app.balootv.movil.ui.componentes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.balootv.cerebro.textos.Frases
import dagger.hilt.android.lifecycle.HiltViewModel
import app.balootv.movil.reproductor.AlmacenFuentes
import app.balootv.cerebro.servicio.Conexion
import app.balootv.cerebro.servicio.Falta
import app.balootv.movil.reproductor.ClaveServicio
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Texto
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Qué falta para reproducir (la clave del servicio, fuentes, las dos o fuentes de otro servicio); null si se puede. */
@HiltViewModel
class ConexionViewModel @Inject constructor(clave: ClaveServicio, fuentes: AlmacenFuentes) : ViewModel() {
    val falta: StateFlow<Falta?> = combine(clave.servicios, fuentes.plantillas) { s, p -> Conexion.falta(s, p) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, Conexion.falta(clave.actuales(), fuentes.actuales()))
}

/**
 * La puerta de «Reproducir» y «Descargar»: [comprobar] hace la acción si se puede o, si falta algo, abre la hoja que
 * lo explica y lleva a Ajustes. Lo ya descargado no pasa por aquí: se ve sin fuentes.
 */
class Puerta internal constructor(private val falta: () -> Falta?, private val abrir: (Falta) -> Unit) {
    fun comprobar(accion: () -> Unit) {
        val f = falta()
        if (f == null) accion() else abrir(f)
    }
}

@Composable
fun rememberPuerta(onAjustes: () -> Unit, onHoja: (Boolean) -> Unit = {}, viewModel: ConexionViewModel = androidx.hilt.navigation.compose.hiltViewModel()): Puerta {
    val falta by viewModel.falta.collectAsStateWithLifecycle()
    var abierta by remember { mutableStateOf<Falta?>(null) }
    var ultima by remember { mutableStateOf<Falta?>(null) }
    if (abierta != null) ultima = abierta
    HojaIrAAjustes(
        abierta != null, ultima?.titulo.orEmpty(), ultima?.texto.orEmpty(),
        onAjustes = { abierta = null; onHoja(false); onAjustes() }, onCerrar = { abierta = null; onHoja(false) },
    )
    return remember(viewModel) { Puerta({ viewModel.falta.value }) { abierta = it; onHoja(true) } }
}

/**
 * Lo que falta para hacer algo, con «Ir a Ajustes» y «Ahora no»: una hoja en el móvil y un panel centrado en la
 * tablet. La usan la puerta de Reproducir y Descargar y, sin cuenta, Visto y Apuntar.
 */
@Composable
fun HojaIrAAjustes(visible: Boolean, titulo: String, texto: String, onAjustes: () -> Unit, onCerrar: () -> Unit) {
    Hoja(visible = visible, onCerrar = onCerrar) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Texto(titulo, estilo = MaterialTheme.typography.titleLarge)
            Texto(texto, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyLarge)
            BotonPrincipal(Frases.navegacion.irAAjustes, onAjustes, modifier = Modifier.fillMaxWidth())
            BotonSecundario(Frases.reproductor.ahoraNo, onCerrar, Modifier.fillMaxWidth())
        }
    }
}
