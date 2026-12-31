package app.balootv.movil.ui.componentes

import app.balootv.cerebro.idioma.RegionEnUso
import androidx.compose.runtime.key
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import app.balootv.cerebro.catalogo.CriterioLogo
import app.balootv.cerebro.catalogo.LogosPlataforma
import app.balootv.cerebro.catalogo.Plataforma
import app.balootv.cerebro.catalogo.TipoFila
import app.balootv.movil.dominio.IMAGENES
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo

/** Los logos de los carteles de toda la app (los pone `MainActivity`); sin ellos, solo los que ya se saben. */
val LocalLogos = staticCompositionLocalOf<LogosPlataforma?> { null }

/** La región en que se ve el contenido, para lo que cada cartel pide por su cuenta. La pone `MainActivity`. */
val LocalRegion = staticCompositionLocalOf { RegionEnUso.actual }

/**
 * La plataforma cuyo logo lleva el cartel de un título, con el criterio de [CriterioLogo] en todas las pantallas.
 * [conocidas]: las plataformas que ya trae su ficha (Inicio, Mi lista), que mandan; si no trae ninguna, se pregunta a
 * TMDB sin frenar el cartel: el logo aparece cuando llega. [elegida]: la del filtro del Catálogo.
 */
@Composable
fun plataformaDelCartel(tipo: TipoFila, tmdbId: Int?, conocidas: List<Int> = emptyList(), elegida: Plataforma? = null): Plataforma? {
    val logos = LocalLogos.current
    val region = LocalRegion.current
    val deFicha = if (conocidas.isNotEmpty()) CriterioLogo.elegir(conocidas, elegida = elegida, region = region) else null
    if (deFicha != null || tmdbId == null || logos == null) return deFicha ?: elegida
    return key(region) {
        val plataforma by produceState(logos.sabida(tipo, tmdbId, elegida), tipo, tmdbId, elegida) {
            value = logos.de(tipo, tmdbId, elegida)
        }
        plataforma
    }
}

/** Lo mismo para un título de la app (Inicio, Buscar, Mi lista). */
@Composable
fun plataformaDelCartel(titulo: Titulo): Plataforma? = plataformaDelCartel(
    if (titulo.tipo == Tipo.SERIE) TipoFila.SERIE else TipoFila.PELICULA,
    titulo.ids.tmdb,
    titulo.plataformas.map { it.id },
)

/** La dirección del logo de [p] en el tamaño de los carteles. */
fun urlLogo(p: Plataforma): String = "$IMAGENES/w92${p.logo}"
