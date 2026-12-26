package app.balootv.movil.ui.componentes

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember

/**
 * Las bandas de aviso (sin conexión, límite de la cuenta) entran las primeras de una lista con claves. La lista se
 * queda anclada en lo que ya se veía y el aviso queda por encima, debajo de la cabecera, sin verse hasta que se tira
 * hacia abajo. Cuando hay más [avisos] que antes y la lista estaba arriba (lo primero que se veía era, como mucho, lo
 * que iba justo detrás de ellos), se vuelve al principio. Si se había bajado más, no se mueve.
 */
@Composable
fun ArribaSiEntraUnAviso(lista: LazyListState, avisos: Int) {
    val antes = remember { mutableIntStateOf(avisos) }
    LaunchedEffect(avisos) {
        val habia = antes.intValue
        antes.intValue = avisos
        if (debeSubir(habia, avisos, lista.firstVisibleItemIndex, lista.isScrollInProgress)) lista.scrollToItem(0)
    }
}

/** La regla de [ArribaSiEntraUnAviso], sin Compose: [primeroVisible] es el índice de lo primero que se ve. */
fun debeSubir(habia: Int, hay: Int, primeroVisible: Int, desplazando: Boolean): Boolean =
    hay > habia && !desplazando && primeroVisible <= hay
