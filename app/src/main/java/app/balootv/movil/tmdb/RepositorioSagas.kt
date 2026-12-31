package app.balootv.movil.tmdb

import app.balootv.cerebro.idioma.regionDeAhora
import app.balootv.movil.dominio.ParteSaga
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.tmdb.dto.aPartes
import javax.inject.Inject

/** Una colección de TMDB tal cual: el nombre (puede faltar) y todas sus partes, estrenadas o no. */
data class ColeccionTmdb(val nombre: String?, val partes: List<ParteSaga>)

/** La saga de una película. Nunca lanza: sin colección o si TMDB falla, null. */
interface RepositorioSagas {
    suspend fun coleccion(tmdbId: Int): ColeccionTmdb?
}

/**
 * `movie/{id}` con la misma URL que la ficha (la caché de 6 h de OkHttp suele tenerla) dice la colección, y
 * `collection/{id}` trae las partes: una sola petición más. No se guarda en Room; lo hace la caché de OkHttp.
 */
class RepositorioSagasRed @Inject constructor(private val api: TmdbApi) : RepositorioSagas {
    override suspend fun coleccion(tmdbId: Int): ColeccionTmdb? = pedir {
        val region = regionDeAhora()
        val id = api.ficha(Tipo.PELICULA.tmdb, tmdbId, region = region).coleccion?.id ?: return@pedir null
        val coleccion = api.coleccion(id, region)
        ColeccionTmdb(coleccion.name, coleccion.aPartes())
    }
}
