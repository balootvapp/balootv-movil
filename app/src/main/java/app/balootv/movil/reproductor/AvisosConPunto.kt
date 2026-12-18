package app.balootv.movil.reproductor

import app.balootv.cerebro.reproduccion.Avance
import app.balootv.movil.dominio.Episodio
import app.balootv.movil.dominio.Ids
import app.balootv.movil.dominio.RecienVisto
import app.balootv.movil.dominio.RecienVistos
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * El orden de lo que pasa cada vez que el reproductor avisa a la cuenta (empezar, pausar, parar):
 *
 * 1. Se anota el punto en [RecienVistos] al momento y sin red, con el título mínimo de la petición y el episodio como
 *    lo numera la tele: «Seguir viendo» y la ficha lo enseñan ya.
 * 2. Se avisa a la cuenta, de uno en uno y por orden de llegada: un «empezar» lento no llega después del «pausar».
 * 3. Después, y con [topeMs] como mucho, el punto se completa con la ficha y el episodio en la numeración de la cuenta
 *    ([completar], que puede ir a la red). Si tarda o falla, se queda el mínimo; si mientras tanto hay otro punto del
 *    mismo título, no se toca.
 *
 * Nada de esto para el reproductor: si anotar o completar fallan, el aviso va igual.
 */
class AvisosConPunto(
    private val recien: RecienVistos,
    private val reloj: Reloj,
    private val topeMs: Long = TOPE_COMPLETAR_MS,
    private val completar: suspend (p: PeticionReproduccion, minimo: Titulo) -> Pair<Titulo?, Episodio?>,
) {
    private val enOrden = Mutex()

    suspend fun avisar(p: PeticionReproduccion, progreso: Double, aviso: suspend () -> Unit) {
        val punto = anotar(p, progreso)
        enOrden.withLock { aviso() }
        if (punto != null) completarPunto(p, punto)
    }

    private fun anotar(p: PeticionReproduccion, progreso: Double): RecienVisto? {
        val tipo = if (p.serie) Tipo.SERIE else Tipo.PELICULA
        val titulo = Titulo.minimo(tipo, Ids(p.tmdbId, p.imdb.takeIf { it.startsWith("tt") }), p.titulo, p.anio)
            .copy(duracionMin = p.duracionMin.takeIf { !p.serie })
        val episodio = p.episodio?.let { Episodio(it.temporada, it.episodio, it.titulo, p.duracionMin) }
        if (p.serie && episodio == null) return null
        val punto = RecienVisto(titulo, episodio, (progreso / 100).toFloat(), reloj.ahora(), terminado = progreso >= Avance.VISTO * 100)
        recien.anotar(punto)
        return punto
    }

    private suspend fun completarPunto(p: PeticionReproduccion, punto: RecienVisto) {
        try {
            val (ficha, episodio) = withTimeoutOrNull(topeMs) { completar(p, punto.titulo) } ?: return
            recien.completar(punto.titulo.clave, punto.en, ficha ?: punto.titulo, episodio)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    companion object {
        /** Lo más que se espera a la ficha y a la numeración para completar el punto. */
        const val TOPE_COMPLETAR_MS = 10_000L
    }
}
