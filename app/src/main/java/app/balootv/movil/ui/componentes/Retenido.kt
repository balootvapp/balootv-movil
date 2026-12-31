package app.balootv.movil.ui.componentes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.currentCompositeKeyHash
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel

/** Donde [rememberRetenido] guarda lo suyo: uno por pantalla (o por la Activity, fuera de las pantallas). */
class Retenidos : ViewModel() {
    internal val estados = mutableMapOf<Int, MutableState<Any?>>()
}

/**
 * Como `remember { mutableStateOf(inicial) }`, pero sobrevive al giro: vive en un ViewModel de la pantalla, por el
 * sitio del código donde se llama (el mismo criterio que `rememberSaveable`). Para lo que una pantalla tiene abierto
 * (una hoja y su título) sin tener que meterlo en el Bundle. Si Android mata la app, se pierde y la hoja empieza
 * cerrada, que es lo que se espera.
 */
@Composable
fun <T> rememberRetenido(inicial: T): MutableState<T> {
    val retenidos: Retenidos = viewModel()
    val sitio = currentCompositeKeyHash
    @Suppress("UNCHECKED_CAST")
    return remember(retenidos, sitio) { retenidos.estados.getOrPut(sitio) { mutableStateOf(inicial) } as MutableState<T> }
}
