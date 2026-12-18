package app.balootv.movil.ui.tema

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration

/**
 * Las clases de ancho de ventana de Material 3: compacto (< 600 dp, el móvil en vertical), medio (600–839, el móvil
 * en horizontal o una tablet pequeña en vertical) y expandido (≥ 840, la tablet). Se decide por el ancho de la
 * ventana, no por el modelo: vale también en pantalla partida y al girar.
 */
enum class Ancho { COMPACTO, MEDIO, EXPANDIDO }

/** Lo que cambia con el ancho. Los tamaños de letra no cambian. */
data class Diseno(
    val ancho: Ancho,
    /** Navegación lateral (`NavigationRail`) en vez de la barra de abajo. */
    val navegacionLateral: Boolean,
    /** Ficha en dos columnas: datos y acciones a un lado; episodios y saga al otro. */
    val fichaDosColumnas: Boolean,
    /** Las hojas, como panel centrado en vez de subir desde abajo de lado a lado. */
    val hojaCentrada: Boolean,
) {
    companion object {
        const val MEDIO_DP = 600
        const val EXPANDIDO_DP = 840

        fun para(anchoDp: Int): Diseno {
            val ancho = when {
                anchoDp >= EXPANDIDO_DP -> Ancho.EXPANDIDO
                anchoDp >= MEDIO_DP -> Ancho.MEDIO
                else -> Ancho.COMPACTO
            }
            return Diseno(
                ancho = ancho,
                navegacionLateral = ancho == Ancho.EXPANDIDO,
                fichaDosColumnas = ancho == Ancho.EXPANDIDO,
                hojaCentrada = ancho != Ancho.COMPACTO,
            )
        }
    }
}

val LocalDiseno = staticCompositionLocalOf { Diseno.para(400) }

/** El diseño que toca a la ventana de ahora. */
@Composable
@ReadOnlyComposable
fun disenoActual(): Diseno = Diseno.para(LocalConfiguration.current.screenWidthDp)
