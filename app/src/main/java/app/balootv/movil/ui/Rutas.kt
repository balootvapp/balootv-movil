package app.balootv.movil.ui

import kotlinx.serialization.Serializable

/**
 * Destinos de la app. Inicio, Ideas, Mi lista, Buscar y Descargas son las pestañas de la barra inferior; Ajustes se abre
 * desde el engranaje de la cabecera de Inicio, y la vinculación con Trakt desde Ajustes.
 */
sealed interface Ruta {
    @Serializable data object Inicio : Ruta
    @Serializable data object Ideas : Ruta
    @Serializable data object MiLista : Ruta
    @Serializable data object Buscar : Ruta
    @Serializable data object Ajustes : Ruta
    @Serializable data object TraktVinculacion : Ruta

    /** Lo descargado para ver sin conexión. */
    @Serializable data object Descargas : Ruta

    /** Todo lo visto, desde «Lo último que has visto» de Inicio. */
    @Serializable data object Historial : Ruta

    /** Ficha de un título; [tipo] es `movie` o `tv`, como en TMDB (`Tipo.tmdb`). */
    @Serializable data class Ficha(val tipo: String, val tmdbId: Int) : Ruta

    companion object {
        /** Las pestañas de la barra inferior, en su orden. */
        val PESTANAS: List<Ruta> = listOf(Inicio, Ideas, MiLista, Buscar, Descargas)
    }
}
