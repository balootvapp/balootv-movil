package app.balootv.movil.episodios

import app.balootv.cerebro.catalogo.LoVistoDeTemporada
import app.balootv.movil.dominio.AccionTitulo
import app.balootv.movil.dominio.EpisodioTele
import app.balootv.movil.dominio.MarcaEpisodio
import app.balootv.movil.dominio.MarcasEpisodios
import app.balootv.movil.dominio.RecienVisto
import app.balootv.movil.dominio.RecienVistos
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.tmdb.RepositorioTitulos
import app.balootv.movil.trakt.ColaEscrituras
import app.balootv.movil.trakt.EstadoCuenta
import app.balootv.movil.trakt.RepositorioVistos
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import javax.inject.Inject

/**
 * El episodio que marca la hoja de una serie: el primero emitido sin ver, como en la tele y con la misma cuenta de lo visto que la
 * ficha. Si la cuenta no dice lo visto, null: marcarlo a ciegas podría contarlo dos veces. En una tarjeta de «Seguir viendo», el suyo.
 */
class EpisodioDelMenu(
    private val ficha: suspend (tmdb: Int) -> Titulo?,
    private val repositorio: RepositorioEpisodios,
    private val conCuenta: suspend () -> Boolean,
    private val marcas: suspend (clave: String) -> List<MarcaEpisodio>,
    private val recien: (clave: String) -> RecienVisto?,
    /** Si la serie se acaba de marcar entera como vista (true) o no vista (false) y aún no ha subido. */
    private val recienEntera: suspend (clave: String) -> Boolean?,
    private val ahora: () -> Instant = Instant::now,
) {
    @Inject constructor(
        titulos: RepositorioTitulos, repositorio: RepositorioEpisodios, cuenta: EstadoCuenta, marcas: MarcasEpisodios, cola: ColaEscrituras,
        recien: RecienVistos, vistos: RepositorioVistos,
    ) : this(
        { titulos.ficha(Tipo.SERIE, it) }, repositorio, { cuenta.servicio.first() != null },
        { clave -> marcas.vigentes(clave, cuenta.servicio.map { it != null }, cola.clavesPorSubir()).first() },
        { recien.puntos.value[it] }, { vistos.recienMarcadas.first()[it] },
    )

    /**
     * Null también si no queda ninguno, si no se saben los episodios o si se tarda demasiado: la hoja se queda sin esa opción.
     * [deLaTarjeta]: el que anuncia la tarjeta de «Seguir viendo», que es el que se marca aunque quede otro antes sin ver.
     */
    suspend fun de(titulo: Titulo, deLaTarjeta: EpisodioTele? = null): AccionTitulo.MarcarQueToca? {
        val tmdb = titulo.ids.tmdb?.takeIf { titulo.tipo == Tipo.SERIE } ?: return null
        return withTimeoutOrNull(TOPE_MS) {
            try {
                if (deLaTarjeta == null) buscar(tmdb)
                else (titulo.takeIf { it.ids.imdb != null } ?: ficha(tmdb))?.let { AccionTitulo.MarcarQueToca(it, deLaTarjeta) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
    }

    private suspend fun buscar(tmdb: Int): AccionTitulo.MarcarQueToca? {
        // De la ficha, que trae el número de IMDb.
        val serie = ficha(tmdb) ?: return null
        val entera = recienEntera(serie.clave)
        if (entera == true) return null
        val emitidos = repositorio.episodios(serie).orEmpty().filter { it.emision?.isAfter(ahora()) == false }
        if (emitidos.isEmpty()) return null
        val enCuenta = if (entera == false || !conCuenta()) emptySet() else repositorio.vistos(serie) ?: return null
        val (si, no) = marcas(serie.clave).partition { it.visto }
        val aqui = recien(serie.clave)?.terminadosVigentes(ahora()).orEmpty().map { it.temporada to it.numero }
        val vistos = enCuenta + si.map { it.temporada to it.numero } - no.mapTo(HashSet()) { it.temporada to it.numero } + aqui
        val toca = LoVistoDeTemporada.queToca(emitidos.map { it.temporada to it.numero }, vistos) ?: return null
        return AccionTitulo.MarcarQueToca(serie, emitidos.first { it.temporada to it.numero == toca })
    }

    private companion object {
        const val TOPE_MS = 6_000L
    }
}
