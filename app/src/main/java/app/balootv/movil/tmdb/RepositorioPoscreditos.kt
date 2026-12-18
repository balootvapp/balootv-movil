package app.balootv.movil.tmdb

import app.balootv.movil.dominio.PalabraClave
import javax.inject.Inject

/** Las palabras clave de una película, para la escena poscréditos (C6). Nunca lanza: si TMDB falla, null. */
interface RepositorioPoscreditos {
    suspend fun palabras(tmdbId: Int): List<PalabraClave>?
}

/** `movie/{id}/keywords`, una petición más por película; no se guarda en Room, lo hace la caché de 6 h de OkHttp. */
class RepositorioPoscreditosRed @Inject constructor(private val api: TmdbApi) : RepositorioPoscreditos {
    override suspend fun palabras(tmdbId: Int): List<PalabraClave>? = pedir {
        api.palabrasClave(tmdbId).keywords.map { PalabraClave(it.id, it.name) }
    }
}
