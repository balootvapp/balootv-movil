package app.balootv.movil.reproductor

import app.balootv.cerebro.reproduccion.Avance
import app.balootv.cerebro.simkl.ClienteSimkl
import app.balootv.cerebro.simkl.EpisodioSimkl
import app.balootv.cerebro.simkl.MedioSimkl
import app.balootv.cerebro.simkl.Reanudar
import app.balootv.cerebro.simkl.TituloSimkl
import app.balootv.movil.dominio.Episodio
import app.balootv.movil.dominio.Ids
import app.balootv.movil.dominio.MarcarEpisodioVisto
import app.balootv.movil.dominio.MarcarVisto
import app.balootv.movil.dominio.RecienVistos
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.dominio.Servicio
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.episodios.RepositorioEpisodios
import app.balootv.movil.simkl.AlmacenSimkl
import app.balootv.movil.simkl.CuentaVinculada
import app.balootv.movil.tmdb.RepositorioTitulos
import app.balootv.movil.trakt.ColaEscrituras
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lo mismo que [SeguimientoTrakt], con SIMKL: `scrobble` al empezar, pausar y parar (así lo de aquí sale en la tele y en
 * Windows, y al revés), y el punto de retomar de `sync/playback`, uno por título. SIMKL guarda un porcentaje: se retoma
 * con el punto de este aparato si es del mismo título y más reciente, y si no con el de SIMKL (el reproductor lo pasa
 * a tiempo cuando sabe la duración). Al parar pasado el 80 %, SIMKL lo da por visto; sin respuesta, va a la cola.
 */
@Singleton
class SeguimientoSimkl @Inject constructor(
    private val cliente: ClienteSimkl,
    private val almacen: AlmacenSimkl,
    private val episodios: RepositorioEpisodios,
    private val cola: ColaEscrituras,
    private val puntos: PuntosLocales,
    private val reloj: Reloj,
) : Seguimiento {

    private suspend fun conSimkl(): Boolean = runCatching { almacen.sesion.first() != null }.getOrDefault(false)

    private fun titulo(p: PeticionReproduccion) = TituloSimkl(
        medio = if (p.serie) MedioSimkl.SERIE else MedioSimkl.PELICULA,
        tmdb = p.tmdbId,
        imdb = p.imdb.takeIf { it.startsWith("tt") },
        titulo = p.titulo,
        anio = p.anio,
    )

    /** El episodio en la numeración de TMDB (la de Trakt, que es la que entiende SIMKL con el id de TMDB). */
    private suspend fun episodio(p: PeticionReproduccion): EpisodioSimkl? {
        val e = p.episodio ?: return null
        val tele = Episodio(e.temporada, e.episodio, e.titulo, null)
        val serie = Titulo.minimo(Tipo.SERIE, Ids(p.tmdbId, p.imdb), p.titulo, p.anio)
        val enTmdb = runCatching { episodios.enTrakt(serie, tele) }.getOrNull() ?: tele
        return EpisodioSimkl(enTmdb.temporada, enTmdb.numero)
    }

    override suspend fun progresoGuardado(p: PeticionReproduccion): Double? {
        val local = puntos.leer(PuntosLocales.clave(p))?.let { Reanudar.Punto(it.progreso, it.en) }
        val remoto = if (conSimkl()) deSimkl(p) else null
        return Reanudar.elegir(local, remoto)?.progreso
    }

    private suspend fun deSimkl(p: PeticionReproduccion): Reanudar.Punto? = try {
        val t = titulo(p)
        val e = if (p.serie) episodio(p) else null
        cliente.pausados().firstOrNull { it.corresponde(t.medio, t.tmdb, t.imdb, e) }
            ?.let { Reanudar.Punto(it.progreso, it.pausadoEn ?: Instant.EPOCH) }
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
        if (!hecho && visto && conSimkl()) {
            // Sin respuesta: que llegue como visto cuando vuelva la red. SIMKL no apunta dos veces lo mismo.
            val ahora = reloj.ahora().truncatedTo(ChronoUnit.SECONDS)
            val e = if (p.serie) episodio(p) else null
            if (e != null) cola.encolar(MarcarEpisodioVisto(p.tmdbId, e.temporada, e.numero, ahora, respaldo = true))
            else if (!p.serie) cola.encolar(MarcarVisto(Tipo.PELICULA, p.tmdbId, ahora, respaldo = true))
        }
    }

    /** true si SIMKL lo apuntó (o ya lo tenía: 409). Sin SIMKL, true: no hay nada que apuntar. */
    private suspend fun scrobble(accion: String, p: PeticionReproduccion, progreso: Double): Boolean {
        if (!conSimkl()) return true
        val e = if (p.serie) episodio(p) ?: return true else null
        return try {
            cliente.scrobble(accion, titulo(p), e, progreso)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }
}

/**
 * El seguimiento de la cuenta vinculada: SIMKL si es SIMKL y, si no, el de Trakt (que sin cuenta solo guarda el punto en
 * el aparato, como siempre). Cada aviso anota antes el punto en [RecienVistos], sin red, para que «Seguir viendo» y la
 * ficha lo enseñen al momento; los avisos van por orden y la ficha del punto se completa después ([AvisosConPunto]).
 */
@Singleton
class SeguimientoDeCuenta @Inject constructor(
    private val trakt: SeguimientoTrakt,
    private val simkl: SeguimientoSimkl,
    private val cuenta: CuentaVinculada,
    recien: RecienVistos,
    private val titulos: RepositorioTitulos,
    private val episodios: RepositorioEpisodios,
    reloj: Reloj,
) : Seguimiento {

    private val avisos = AvisosConPunto(recien, reloj) { p, minimo -> completar(p, minimo) }

    private suspend fun actual(): Seguimiento = if (cuenta.servicio.first() == Servicio.SIMKL) simkl else trakt

    override suspend fun progresoGuardado(p: PeticionReproduccion): Double? = actual().progresoGuardado(p)

    override suspend fun empezar(p: PeticionReproduccion, progreso: Double) =
        avisos.avisar(p, progreso) { actual().empezar(p, progreso) }

    override suspend fun pausar(p: PeticionReproduccion, progreso: Double) =
        avisos.avisar(p, progreso) { actual().pausar(p, progreso) }

    override suspend fun parar(p: PeticionReproduccion, progreso: Double) =
        avisos.avisar(p, progreso) { actual().parar(p, progreso) }

    /** La ficha guardada de TMDB (la de la tarjeta) y, de una serie, el episodio en la numeración de Trakt. */
    private suspend fun completar(p: PeticionReproduccion, minimo: Titulo): Pair<Titulo?, Episodio?> {
        val ficha = titulos.ficha(minimo.tipo, p.tmdbId)
        val episodio = p.episodio?.let { e ->
            val tele = Episodio(e.temporada, e.episodio, e.titulo, p.duracionMin)
            try {
                episodios.enTrakt(minimo, tele)?.copy(nombre = e.titulo, duracionMin = p.duracionMin)
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
                null
            }
        }
        return ficha to episodio
    }
}
