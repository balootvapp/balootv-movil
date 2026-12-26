package app.balootv.movil.ui

import kotlinx.serialization.Serializable

/**
 * Destinos de la app. Inicio, Catálogo, Mi lista, Buscar y Descargas son las pestañas de la barra inferior; Ajustes se abre
 * desde el engranaje de la cabecera de Inicio, y la vinculación con Trakt desde Ajustes.
 */
sealed interface Ruta {
    @Serializable data object Inicio : Ruta
    /** Películas, Series y Anime por plataformas (el catálogo de la tele y de Windows). */
    @Serializable data object Catalogo : Ruta
    @Serializable data object MiLista : Ruta
    @Serializable data object Buscar : Ruta
    @Serializable data object Ajustes : Ruta

    /**
     * Una pantalla de Ajustes ([pagina] es el nombre de `PaginaAjustes`: CUENTA, SERVICIOS…). En la tablet se pinta con
     * la lista al lado, con esa página abierta.
     */
    @Serializable data class AjustesDetalle(val pagina: String) : Ruta
    @Serializable data object TraktVinculacion : Ruta
    @Serializable data object SimklVinculacion : Ruta

    /** Lo descargado para ver sin conexión. */
    @Serializable data object Descargas : Ruta

    /** Todo lo visto, desde «Lo último que has visto» de Inicio. */
    @Serializable data object Historial : Ruta

    /** Ficha de un título; [tipo] es `movie` o `tv`, como en TMDB (`Tipo.tmdb`). */
    /** [temporada] y [episodio] (como los numera la tele): la ficha de una serie se abre en ese episodio. */
    @Serializable data class Ficha(val tipo: String, val tmdbId: Int, val temporada: Int? = null, val episodio: Int? = null) : Ruta

    /**
     * Las películas y series de una persona de «Dirección y reparto»: [id] de TMDB, su [nombre] para la
     * barra y [papel] (nombre de `PapelFicha`), que decide si es lo dirigido o creado o donde actúa.
     */
    @Serializable data class Persona(val id: Int, val nombre: String, val papel: String) : Ruta

    companion object {
        /** Las pestañas de la barra inferior, en su orden. */
        val PESTANAS: List<Ruta> = listOf(Inicio, Catalogo, MiLista, Buscar, Descargas)
    }
}
