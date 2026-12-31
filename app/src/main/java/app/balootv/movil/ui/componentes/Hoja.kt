package app.balootv.movil.ui.componentes

import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshotFlow
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.ui.tema.Movimiento
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.LocalDiseno
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Texto

/**
 * La hoja de Material 3 (`ModalBottomSheet`), opaca y sin tocar su movimiento: sube con el muelle del tema, se baja con
 * el dedo, el asa, el velo o Atrás (con el atrás predictivo). Al pasar [visible] a falso baja animada y después se
 * quita. Vive en su propia ventana: dentro no se piden posiciones respecto a la pantalla de debajo. Las dos formas se
 * desplazan por dentro (con la letra al 200 % no caben), así que [content] no lleva su propio `verticalScroll`: dos
 * anidados cierran la app (pasó en la tablet al tocar un resultado de Apuntar).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Hoja(visible: Boolean, onCerrar: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val estado = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // En la tablet y en horizontal, un panel centrado: una hoja de lado a lado sería una tira enorme.
    val centrada = LocalDiseno.current.hojaCentrada
    // El panel aparece y se va con un fundido y un poco de escala (200 ms, sin rebote), como la hoja sube y baja.
    val aparicion = remember { MutableTransitionState(false) }
    var mostrar by remember { mutableStateOf(visible) }
    LaunchedEffect(visible) {
        if (visible) {
            mostrar = true
        } else if (mostrar) {
            if (centrada) {
                aparicion.targetState = false
                snapshotFlow { aparicion.isIdle }.first { it }
            } else {
                estado.hide()
            }
            mostrar = false
        }
    }
    if (!mostrar) return
    if (centrada) {
        SideEffect { if (visible) aparicion.targetState = true }
        Dialog(onDismissRequest = onCerrar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            AnimatedVisibility(
                visibleState = aparicion,
                enter = fadeIn(Movimiento.transicion()) +
                    scaleIn(tween(Movimiento.CORTO, easing = Movimiento.Entrada), initialScale = Movimiento.ESCALA_PANEL),
                exit = fadeOut(Movimiento.transicion()) +
                    scaleOut(Movimiento.transicion(), targetScale = Movimiento.ESCALA_PANEL),
            ) {
                Surface(
                    shape = RoundedCornerShape(Formas.Tarjeta),
                    color = Colores.Superficie,
                    modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(0.9f).heightIn(max = 640.dp),
                ) {
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        content = content,
                    )
                }
            }
        }
        return
    }
    ModalBottomSheet(onDismissRequest = onCerrar, sheetState = estado, containerColor = Colores.Superficie) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, heightDp = 480)
@Composable
private fun VistaHoja() = TemaBalooTV {
    Hoja(visible = true, onCerrar = {}) {
        Texto("Pensión Albatros", estilo = MaterialTheme.typography.titleLarge)
        BotonPrincipal(Frases.navegacion.abrirLaFicha, {}, modifier = Modifier.fillMaxWidth())
        BotonSecundario(Frases.ficha.visto, {}, Modifier.fillMaxWidth())
    }
}
