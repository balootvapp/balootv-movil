package app.balootv.movil.reproductor

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import app.balootv.cerebro.reproduccion.Avance
import app.balootv.movil.dominio.Episodio
import app.balootv.movil.dominio.EpisodioTele
import app.balootv.movil.dominio.Ids
import app.balootv.movil.dominio.MarcarEpisodioVisto
import app.balootv.movil.dominio.MarcarVisto
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.episodios.RepositorioEpisodios
import app.balootv.movil.trakt.AlmacenSesion
import app.balootv.movil.trakt.ColaEscrituras
import app.balootv.movil.trakt.TraktApi
import app.balootv.movil.trakt.dto.TraktIdsDto
import app.balootv.movil.trakt.dto.TraktScrobbleDto
import app.balootv.movil.trakt.dto.TraktScrobbleEpisodeDto
import app.balootv.movil.trakt.dto.TraktScrobbleItemDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * El punto de cada título o episodio en el móvil, para retomar sin Trakt o sin red. Clave: `tmdb:serie:T:E`.
 */
@Singleton
class PuntosLocales @Inject constructor(@Named("puntos") private val datos: DataStore<Preferences>) {

    data class Punto(val progreso: Double, val en: Instant)

    suspend fun leer(clave: String): Punto? =
        datos.data.catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }.map { it[stringPreferencesKey(clave)] }.first()
            ?.split(';')?.takeIf { it.size == 2 }
            ?.let { (p, en) -> runCatching { Punto(p.toDouble(), Instant.ofEpochMilli(en.toLong())) }.getOrNull() }

    suspend fun guardar(clave: String, progreso: Double, en: Instant) {
        datos.edit { it[stringPreferencesKey(clave)] = "$progreso;${en.toEpochMilli()}" }
    }

    suspend fun borrar(clave: String) {
        datos.edit { it.remove(stringPreferencesKey(clave)) }
    }

    companion object {
        fun clave(p: PeticionReproduccion): String = p.clave
    }
}

/**
 * Progreso y Trakt en los dos sentidos, como la tele: al empezar, pausar y parar se apunta en Trakt con `scrobble`
 * (así lo que se ve en el móvil sale en Seguir viendo de la tele, y al revés, porque el punto de retomar se lee de
 * `sync/playback`). Al parar pasado el 80 %, Trakt lo da por visto; si no hay red, va a la cola de escrituras como
 * visto. El punto se guarda también en el móvil: sin Trakt o sin red se retoma igual.
 *
 * La numeración: los addons y la tele cuentan los episodios como Cinemeta; Trakt, a su manera
 * ([RepositorioEpisodios.enTrakt]).
 */
@Singleton
class SeguimientoTrakt @Inject constructor(
    private val api: TraktApi,
    private val sesion: AlmacenSesion,
    private val episodios: RepositorioEpisodios,
    private val cola: ColaEscrituras,
    private val puntos: PuntosLocales,
    private val reloj: Reloj,
) : Seguimiento, BuscadorSiguiente {

    private suspend fun conTrakt(): Boolean = runCatching { sesion.sesion.first() != null }.getOrDefault(false)

    private fun serie(p: PeticionReproduccion) = Titulo.minimo(Tipo.SERIE, Ids(p.tmdbId, p.imdb), p.titulo, p.anio)

    /**
     * El episodio de [p] en la numeración de Trakt (si no se sabe pasar, el mismo número). Sin su nombre, que va traducido y allí no casa
     * con ninguno: así se busca con el de Cinemeta.
     */
    private suspend fun enTrakt(p: PeticionReproduccion): Episodio? {
        val e = p.episodio ?: return null
        val tele = Episodio(e.temporada, e.episodio, null, null)
        return runCatching { episodios.enTrakt(serie(p), tele) }.getOrNull() ?: tele
    }

    override suspend fun progresoGuardado(p: PeticionReproduccion): Double? {
        val local = puntos.leer(PuntosLocales.clave(p))
        val remoto = if (conTrakt()) deTrakt(p) else null
        val elegido = listOfNotNull(local, remoto).maxByOrNull { it.en } ?: return null
        return elegido.progreso
    }

    private suspend fun deTrakt(p: PeticionReproduccion): PuntosLocales.Punto? = try {
        val lista = api.getPlayback().takeIf { it.isSuccessful }?.body().orEmpty()
        val episodio = enTrakt(p)
        val item = lista.firstOrNull { i ->
            if (!p.serie) i.movie?.ids?.tmdb == p.tmdbId || (i.movie?.ids?.imdb != null && i.movie.ids.imdb == p.imdb)
            else (i.show?.ids?.tmdb == p.tmdbId || (i.show?.ids?.imdb != null && i.show.ids.imdb == p.imdb)) &&
                i.episode?.season == episodio?.temporada && i.episode?.number == episodio?.numero
        }
        item?.progress?.let { pr ->
            PuntosLocales.Punto(pr.toDouble(), item.pausedAt?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: Instant.EPOCH)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    override suspend fun empezar(p: PeticionReproduccion, progreso: Double) {
        scrobble("start", p, progreso)
    }

    override suspend fun pausar(p: PeticionReproduccion, progreso: Double) {
        puntos.guardar(PuntosLocales.clave(p), progreso, reloj.ahora())
        scrobble("pause", p, progreso)
    }

    override suspend fun parar(p: PeticionReproduccion, progreso: Double) {
        val visto = progreso >= Avance.VISTO * 100
        if (visto) puntos.borrar(PuntosLocales.clave(p)) else puntos.guardar(PuntosLocales.clave(p), progreso, reloj.ahora())
        val hecho = scrobble("stop", p, progreso)
        if (!hecho && visto && conTrakt()) {
            // Sin respuesta: que llegue a Trakt como visto cuando vuelva la red (la cola sube sola). Si el «stop» sí
            // llegó y solo se perdió la respuesta, la cola lo ve en el historial y no lo apunta dos veces.
            val ahora = reloj.ahora().truncatedTo(ChronoUnit.SECONDS)
            val e = enTrakt(p)
            if (e != null) cola.encolar(MarcarEpisodioVisto(p.tmdbId, e.temporada, e.numero, ahora, respaldo = true))
            else cola.encolar(MarcarVisto(Tipo.PELICULA, p.tmdbId, ahora, respaldo = true))
        }
    }

    /** true si Trakt lo apuntó (o ya lo tenía: 409). Sin Trakt, true: no hay nada que apuntar. */
    private suspend fun scrobble(accion: String, p: PeticionReproduccion, progreso: Double): Boolean {
        if (!conTrakt()) return true
        val ids = TraktIdsDto(tmdb = p.tmdbId, imdb = p.imdb.takeIf { it.startsWith("tt") })
        val cuerpo = if (p.serie) {
            val e = enTrakt(p) ?: return true
            TraktScrobbleDto(show = TraktScrobbleItemDto(ids), episode = TraktScrobbleEpisodeDto(e.temporada, e.numero), progress = progreso)
        } else {
            TraktScrobbleDto(movie = TraktScrobbleItemDto(ids), progress = progreso)
        }
        return try {
            val r = api.scrobble(accion, cuerpo)
            r.body()?.close()
            r.errorBody()?.close()
            r.isSuccessful || r.code() == 409
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    override suspend fun despues(p: PeticionReproduccion, e: EpisodioReproducible): EpisodioReproducible? {
        val lista = runCatching { episodios.episodios(serie(p)) }.getOrNull().orEmpty()
            .filter { it.temporada > 0 }
            .sortedWith(compareBy({ it.temporada }, { it.numero }))
        val i = lista.indexOfFirst { it.temporada == e.temporada && it.numero == e.episodio }
        // Uno sin estrenar no se ofrece: no hay enlaces todavía.
        val s = lista.getOrNull(i + 1)?.takeIf { i >= 0 && (it.emision == null || !it.emision.isAfter(reloj.ahora())) } ?: return null
        return EpisodioReproducible(s.temporada, s.numero, s.nombre)
    }

    override suspend fun conNombres(p: PeticionReproduccion): PeticionReproduccion {
        if (!p.serie) return p
        suspend fun traducido(e: EpisodioReproducible): EpisodioReproducible {
            val suyo = try {
                episodios.enCastellano(serie(p), e.temporada, listOf(EpisodioTele(e.temporada, e.episodio, e.titulo))).firstOrNull()
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
                null
            }
            return e.copy(titulo = suyo?.nombre?.takeIf { it.isNotBlank() } ?: e.titulo)
        }
        return p.copy(episodio = p.episodio?.let { traducido(it) }, siguiente = p.siguiente?.let { traducido(it) })
    }
}
