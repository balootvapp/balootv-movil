package app.balootv.movil.episodios

import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** La nota de IMDb de un título, la única que enseña BalooTV (en la ficha, como la tele). Nunca lanza. */
interface RepositorioNotas {
    /** Null sin IMDb, sin nota o si Cinemeta falla. */
    suspend fun imdb(titulo: Titulo): Float?
}

/**
 * De Cinemeta por el id de IMDb, como `NotaImdb.kt` de la tele. Se recuerda en memoria mientras vive la app, también
 * que no tiene nota; un fallo de red no se recuerda.
 */
@Singleton
class RepositorioNotasCinemeta @Inject constructor(private val cinemeta: CinemetaApi) : RepositorioNotas {

    private val cerrojo = Mutex()
    private val notas = mutableMapOf<String, Float?>()

    override suspend fun imdb(titulo: Titulo): Float? {
        val imdb = titulo.ids.imdb ?: return null
        val clave = "${titulo.tipo}|$imdb"
        cerrojo.withLock { if (clave in notas) return notas[clave] }
        val respuesta = pedir { cinemeta.meta(if (titulo.tipo == Tipo.SERIE) "series" else "movie", imdb) } ?: return null
        val nota = Cinemeta.nota(respuesta)
        cerrojo.withLock { notas[clave] = nota }
        return nota
    }
}
