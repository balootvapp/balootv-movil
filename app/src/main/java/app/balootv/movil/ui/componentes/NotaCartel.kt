package app.balootv.movil.ui.componentes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import app.balootv.cerebro.catalogo.NotasCarteles
import app.balootv.cerebro.catalogo.TipoFila
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo

/**
 * Las notas de IMDb de los carteles (las pone `MainActivity`). Null con el ajuste «Nota de IMDb en los carteles»
 * apagado: entonces no se pide nada ni se pinta nada.
 */
val LocalNotas = staticCompositionLocalOf<NotasCarteles?> { null }

/** La nota de IMDb del cartel de un título; llega sin frenar el cartel. Null sin ajuste, sin nota o sin saberla. */
@Composable
fun notaDelCartel(tipo: TipoFila, tmdbId: Int?): Float? {
    val notas = LocalNotas.current ?: return null
    if (tmdbId == null) return null
    val nota by produceState(notas.sabida(tipo, tmdbId), tipo, tmdbId, notas) { value = notas.de(tipo, tmdbId) }
    return nota
}

/** Lo mismo para un título de la app (Inicio, Mi lista, la saga). */
@Composable
fun notaDelCartel(titulo: Titulo): Float? =
    notaDelCartel(if (titulo.tipo == Tipo.SERIE) TipoFila.SERIE else TipoFila.PELICULA, titulo.ids.tmdb)
