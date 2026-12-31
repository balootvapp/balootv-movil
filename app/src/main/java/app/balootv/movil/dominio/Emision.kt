package app.balootv.movil.dominio

import java.time.LocalDate

/** Un episodio de la ficha de TMDB (`last_episode_to_air`, `next_episode_to_air`); `fecha` puede faltar. */
data class EpisodioEmitido(val temporada: Int, val numero: Int, val nombre: String?, val fecha: LocalDate?)

/**
 * Cómo va la emisión de una serie según TMDB. `enEmision`: `status` es «Returning Series» o «In Production», o
 * `in_production`. `titulo` es la ficha que vino en la misma respuesta. `estrenos`: temporada de TMDB → fecha de su
 * episodio 1, solo las que la tienen.
 */
data class SerieEmision(
    val enEmision: Boolean,
    val ultimoEpisodio: EpisodioEmitido?,
    val proximoEpisodio: EpisodioEmitido?,
    val titulo: Titulo? = null,
    val estrenos: Map<Int, LocalDate> = emptyMap(),
)
