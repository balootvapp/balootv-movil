package app.balootv.movil.tmdb

import app.balootv.cerebro.catalogo.Papel
import app.balootv.cerebro.catalogo.Reparto
import app.balootv.cerebro.catalogo.TipoFila
import app.balootv.cerebro.idioma.regionDeAhora
import app.balootv.movil.dominio.IMAGENES
import app.balootv.movil.dominio.Ids
import app.balootv.movil.dominio.PapelFicha
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.balootv.cerebro.catalogo.Titulo as TituloTmdb

/** Las películas y series de una persona de «Dirección y reparto». Nunca lanza: si TMDB falla, null. */
interface RepositorioPersonas {
    suspend fun filmografia(id: Int, papel: PapelFicha): List<Titulo>?
}

/**
 * `person/{id}/combined_credits`, solo al abrir la pantalla de la persona, elegido con la regla de `:cerebro`
 * (`Reparto.filmografia`). No se guarda en Room; lo hace la caché de 6 h de OkHttp.
 */
class RepositorioPersonasRed @Inject constructor(private val api: TmdbApi) : RepositorioPersonas {
    override suspend fun filmografia(id: Int, papel: PapelFicha): List<Titulo>? {
        val cuerpo = pedir { api.filmografia(id, regionDeAhora()).use { it.string() } } ?: return null
        // La lectura del JSON (cientos de KB en un actor con muchos créditos), fuera del hilo principal.
        return withContext(Dispatchers.Default) {
            Reparto.filmografia(cuerpo, Papel.valueOf(papel.name))?.map { it.aTitulo() }
        }
    }
}

/** Un título de `:cerebro` como lo enseña el móvil (cartel w342, como el resto de la app). */
internal fun TituloTmdb.aTitulo(): Titulo = Titulo(
    tipo = if (tipo == TipoFila.SERIE) Tipo.SERIE else Tipo.PELICULA,
    ids = Ids(tmdb = tmdbId),
    titulo = nombre,
    tituloOriginal = nombreOriginal,
    anio = fecha?.take(4)?.toIntOrNull(),
    cartel = poster?.let { "$IMAGENES/w342$it" },
    fondo = fondo?.let { "$IMAGENES/w780$it" },
    sinopsis = sinopsis,
    notaTmdb = nota?.toFloat()?.takeIf { it > 0f },
    idiomaOriginal = idiomaOriginal,
)
