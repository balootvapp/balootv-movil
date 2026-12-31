package app.balootv.movil.tmdb

import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonEncodingException
import app.balootv.movil.dominio.SerieEmision
import app.balootv.movil.datos.FichaCacheDao
import app.balootv.movil.datos.entidades.FichaCacheEntidad
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.tmdb.dto.aEmision
import app.balootv.movil.tmdb.dto.aLista
import app.balootv.movil.tmdb.dto.aTitulo
import app.balootv.movil.tmdb.dto.aTitulos
import app.balootv.movil.tmdb.dto.fila
import app.balootv.cerebro.catalogo.Reparto
import app.balootv.cerebro.idioma.enUnaRegion
import app.balootv.cerebro.idioma.regionDeAhora
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import java.time.Duration
import javax.inject.Inject

/**
 * Fichas y búsquedas de TMDB en el idioma de la región. Nunca lanza: si TMDB falla, null. Una búsqueda sin nada es una lista
 * vacía, para que Añadir distinga «no hay nada» de «sin conexión».
 */
interface RepositorioTitulos {
    suspend fun ficha(tipo: Tipo, tmdbId: Int): Titulo?
    suspend fun porImdb(imdb: String): Titulo?
    suspend fun buscar(texto: String): List<Titulo>?

    /** Lo último emitido y lo próximo de una serie, pedido siempre a TMDB (sin caché); null si TMDB falla. */
    suspend fun emisionSerie(tmdbId: Int): SerieEmision?

    /** Una lista de TMDB de [tipo] (`TmdbApi.lista`), sin guardar; null si TMDB falla. */
    suspend fun lista(ruta: String, tipo: Tipo, parametros: Map<String, String> = emptyMap(), votosMinimos: Int = 0): List<Titulo>? = null
}

/**
 * Las fichas se guardan en Room 7 días por `(tipo, tmdbId)` y región. Una a la que le faltó por red lo de otro idioma se enseña, pero no se guarda. Pasado ese tiempo se piden otra vez; si entonces no
 * hay red, vale lo guardado, por viejo que sea (nunca vacío). Las búsquedas no se guardan en Room: solo
 * en la caché de 6 h de OkHttp.
 */
class RepositorioTitulosTmdb @Inject constructor(
    private val api: TmdbApi,
    private val dao: FichaCacheDao,
    private val reloj: Reloj,
) : RepositorioTitulos {

    override suspend fun ficha(tipo: Tipo, tmdbId: Int): Titulo? {
        val region = regionDeAhora()
        val guardada = dao.leer(tipo, tmdbId, region.enClave)
        val titulo = guardada?.let(::descodificar)
        // Lo guardado antes de los géneros, del idioma original (que decide el anime) o del reparto se pide
        // otra vez aunque no haya caducado; sin red, vale como está.
        if (guardada != null && titulo?.generos != null && titulo.idiomaOriginal != null && titulo.reparto != null && reloj.ahora().toEpochMilli() - guardada.guardadoEn < CADUCIDAD.toMillis()) {
            return titulo
        }

        val ficha = pedir { api.ficha(tipo.tmdb, tmdbId, anexos = "$ANEXOS_FICHA,${Reparto.anexo(tipo.fila)}", region = region) } ?: return titulo
        val nueva = ficha.aTitulo(tipo, region)
        if (ficha.incompleta == true) return titulo ?: nueva
        dao.guardar(FichaCacheEntidad(tipo, tmdbId, json.encodeToString(Titulo.serializer(), nueva), reloj.ahora().toEpochMilli(), region.enClave))
        return nueva
    }

    override suspend fun porImdb(imdb: String): Titulo? = enUnaRegion {
        val encontrado = pedir { api.porImdb(imdb, region = regionDeAhora()).aTitulo(imdb) }
        encontrado?.ids?.tmdb?.let { ficha(encontrado.tipo, it) } ?: encontrado
    }

    override suspend fun buscar(texto: String): List<Titulo>? {
        if (texto.isBlank()) return emptyList()
        return pedir { api.buscar(texto.trim(), regionDeAhora()).aTitulos() }
    }

    override suspend fun emisionSerie(tmdbId: Int): SerieEmision? {
        val region = regionDeAhora()
        return pedir { api.emision(tmdbId, region = region).takeIf { it.incompleta != true }?.aEmision(region) }
    }

    override suspend fun lista(ruta: String, tipo: Tipo, parametros: Map<String, String>, votosMinimos: Int): List<Titulo>? =
        pedir { api.lista(ruta, parametros, regionDeAhora()).takeIf { it.incompleta != true }?.aLista(tipo, votosMinimos) }

    private fun descodificar(entidad: FichaCacheEntidad): Titulo? =
        try {
            json.decodeFromString(Titulo.serializer(), entidad.json)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    private companion object {
        val CADUCIDAD: Duration = Duration.ofDays(7)
        val json = Json { ignoreUnknownKeys = true }
    }
}

/** Sin red, una respuesta de error o un JSON que no se entiende: null. La cancelación sí se propaga. */
internal suspend fun <T> pedir(bloque: suspend () -> T): T? =
    try {
        bloque()
    } catch (_: IOException) {
        null
    } catch (_: HttpException) {
        null
    } catch (_: JsonDataException) {
        null
    } catch (_: JsonEncodingException) {
        null
    }
