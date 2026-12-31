package app.balootv.movil.ui.componentes

import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.ui.LocalHuecoInferior
import app.balootv.movil.ui.tema.LocalPaleta

/**
 * El marco de Material 3 de una pantalla (Cristal §5, «Marco»): la escena de [imagen] detrás, la barra superior de
 * cristal arriba y el contenido, que pasa por debajo de las barras para que se vea desenfocado. [contenido] recibe el
 * margen que debe dejar (arriba la barra superior; abajo la de navegación, si la hay).
 *
 * Con [grande], la barra lleva el título grande que se pliega al desplazar (pantallas raíz); si no, la pequeña.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaConMarco(
    titulo: String,
    imagen: String? = null,
    grande: Boolean = false,
    onAtras: (() -> Unit)? = null,
    acciones: @Composable RowScope.() -> Unit = {},
    contenido: @Composable BoxScope.(PaddingValues) -> Unit,
) {
    val plegado: TopAppBarScrollBehavior =
        if (grande) TopAppBarDefaults.exitUntilCollapsedScrollBehavior() else TopAppBarDefaults.pinnedScrollBehavior()
    val p = LocalPaleta.current
    val colores = TopAppBarDefaults.topAppBarColors(
        containerColor = Color.Transparent,
        scrolledContainerColor = Color.Transparent,
        titleContentColor = p.texto,
        navigationIconContentColor = p.texto,
        actionIconContentColor = p.texto2,
    )
    val atras: @Composable () -> Unit = {
        if (onAtras != null) IconButton(onClick = onAtras) { Icono(Iconos.Atras, Frases.navegacion.volver, color = LocalContentColor.current) }
    }
    // Con barra de navegación, el hueco ya lleva dentro la del sistema; sin ella, solo la del sistema.
    val hueco = LocalHuecoInferior.current
    val sistema = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Escena(imagen) {
        Scaffold(
            modifier = Modifier.fillMaxSize().nestedScroll(plegado.nestedScrollConnection),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                if (grande) {
                    LargeTopAppBar(
                        title = { Text(titulo, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        navigationIcon = atras,
                        actions = acciones,
                        colors = colores,
                        scrollBehavior = plegado,
                        modifier = Modifier.cristalBarra(),
                    )
                } else {
                    TopAppBar(
                        title = { Text(titulo, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        navigationIcon = atras,
                        actions = acciones,
                        colors = colores,
                        scrollBehavior = plegado,
                        modifier = Modifier.cristalBarra(),
                    )
                }
            },
        ) { relleno ->
            val dir = LocalLayoutDirection.current
            val margen = PaddingValues(
                start = relleno.calculateStartPadding(dir),
                top = relleno.calculateTopPadding(),
                end = relleno.calculateEndPadding(dir),
                bottom = relleno.calculateBottomPadding() + maxOf(hueco, sistema) + 16.dp,
            )
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().fuenteCristal()) { contenido(margen) }
        }
    }
}
