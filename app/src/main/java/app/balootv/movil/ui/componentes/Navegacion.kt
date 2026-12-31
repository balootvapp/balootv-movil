package app.balootv.movil.ui.componentes

import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.ui.unit.dp
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.ui.Ruta
import app.balootv.movil.ui.tema.SinEscalaDeLetra
import app.balootv.movil.ui.tema.TemaBalooTV

/**
 * La barra de navegación de Material 3 (la flexible, `ShortNavigationBar`) con etiquetas y la píldora detrás del
 * elegido, sobre el cristal de la casa: desenfoca lo que pasa por debajo. Con la letra del sistema muy grande
 * ([soloEtiquetaElegida]) solo rotula la elegida; las demás dicen su nombre a TalkBack.
 */
@Composable
fun BarraNavegacion(actual: Ruta, onElegir: (Ruta) -> Unit, modifier: Modifier = Modifier) {
    val soloElegida = soloEtiquetaElegida(LocalDensity.current.fontScale)
    // Los cinco destinos no caben en el ancho de un móvil con «Tamaño del texto» en Muy grande: la barra no lo sigue.
    SinEscalaDeLetra {
        ShortNavigationBar(modifier = modifier.cristalBarra(), containerColor = Color.Transparent) {
            Ruta.PESTANAS.forEach { ruta ->
                val elegida = ruta == actual
                ShortNavigationBarItem(
                    selected = elegida,
                    onClick = { onElegir(ruta) },
                    icon = { Icono(iconoDe(ruta, elegido = elegida), if (soloElegida && !elegida) nombreDe(ruta) else null, color = LocalContentColor.current) },
                    label = if (soloElegida && !elegida) null else { { Text(nombreDe(ruta), maxLines = 1) } },
                )
            }
        }
    }
}

/**
 * La navegación lateral de la tablet (`NavigationRail` de Material 3): los mismos destinos y la misma píldora, en
 * columna y centrados en alto, sobre el fondo.
 */
@Composable
fun RielNavegacion(actual: Ruta, onElegir: (Ruta) -> Unit, modifier: Modifier = Modifier) {
    val soloElegida = soloEtiquetaElegida(LocalDensity.current.fontScale)
    NavigationRail(
        modifier = modifier.fillMaxHeight(),
        containerColor = Color.Transparent,
        // También el recorte de la cámara: en horizontal puede caer justo del lado del riel.
        windowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Vertical + WindowInsetsSides.Start),
    ) {
        Spacer(Modifier.weight(1f))
        Ruta.PESTANAS.forEach { ruta ->
            NavigationRailItem(
                selected = ruta == actual,
                onClick = { onElegir(ruta) },
                icon = { Icono(iconoDe(ruta, elegido = ruta == actual), null, color = LocalContentColor.current) },
                label = { Text(nombreDe(ruta), maxLines = 1) },
                alwaysShowLabel = !soloElegida,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
        Spacer(Modifier.weight(1f))
    }
}

/** Desde la letra del sistema al 150 %, la navegación solo rotula el destino elegido: con todas, no caben. */
fun soloEtiquetaElegida(escalaLetra: Float): Boolean = escalaLetra >= 1.5f

/** El icono de cada destino de primer nivel: contorno en reposo y relleno al elegirlo. */
fun iconoDe(ruta: Ruta, elegido: Boolean = false): Int = when (ruta) {
    Ruta.Catalogo -> if (elegido) Iconos.CatalogoRelleno else Iconos.Catalogo
    Ruta.MiLista -> if (elegido) Iconos.MiListaRelleno else Iconos.MiLista
    Ruta.Buscar -> Iconos.Buscar
    Ruta.Descargas -> if (elegido) Iconos.DescargasRelleno else Iconos.Descargas
    else -> if (elegido) Iconos.InicioRelleno else Iconos.Inicio
}

/** El nombre de cada destino de primer nivel, de una o dos palabras. */
fun nombreDe(ruta: Ruta): String = when (ruta) {
    Ruta.Catalogo -> Frases.navegacion.catalogo
    Ruta.MiLista -> Frases.ficha.miLista
    Ruta.Buscar -> Frases.navegacion.buscar
    Ruta.Descargas -> Frases.descargas.descargas
    else -> Frases.navegacion.inicio
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10)
@Composable
private fun VistaBarraNavegacion() = TemaBalooTV {
    Column { BarraNavegacion(Ruta.Inicio, {}) }
}
