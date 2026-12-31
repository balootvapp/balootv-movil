package app.balootv.movil.episodios

import app.balootv.cerebro.catalogo.EntradaEpisodio
import app.balootv.movil.trakt.dto.TraktSeasonDto

/** Las temporadas de Trakt (`shows/{id}/seasons?extended=episodes`) como entradas, sin especiales. */
fun List<TraktSeasonDto>.aEntradas(): List<EntradaEpisodio> =
    filter { (it.number ?: 0) > 0 }.flatMap { temporada ->
        temporada.episodes.orEmpty().mapNotNull { episodio ->
            val t = episodio.season ?: temporada.number ?: return@mapNotNull null
            EntradaEpisodio(t, episodio.number ?: return@mapNotNull null, episodio.title)
        }
    }
