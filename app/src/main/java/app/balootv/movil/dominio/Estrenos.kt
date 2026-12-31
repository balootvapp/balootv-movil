package app.balootv.movil.dominio

import app.balootv.cerebro.idioma.RegionEnUso
import java.time.ZoneId
import app.balootv.cerebro.inicio.SerieSeguida
import app.balootv.cerebro.inicio.EpisodiosSemana
import app.balootv.cerebro.inicio.ProximoEpisodio
import kotlinx.serialization.Serializable
import java.time.LocalDate

/**
 * Una serie vista y las fechas de estreno de sus temporadas. [estrenos]: número de temporada de TMDB → fecha del
 * episodio 1, solo las que la tienen. [ultimaTemporadaVista]: la mayor con algún episodio visto; 0 si ninguna.
 */
@Serializable
data class SerieEstrenos(
    val titulo: Titulo,
    val ultimaTemporadaVista: Int,
    val estrenos: Map<Int, @Serializable(with = FechaIso::class) LocalDate>,
    /** El próximo episodio por salir, con la numeración de TMDB; null si TMDB no lo sabe o en lo guardado antes. */
    val proximo: ProximoEpisodio? = null,
)

/** El estreno de la temporada [temporada] (numeración de TMDB) de una serie. */
data class Estreno(val titulo: Titulo, val temporada: Int, val fecha: LocalDate)

/**
 * Contrato C3: la fila «Temporada nueva disponible», igual en el móvil y en la tele. Solo la temporada
 * siguiente a la última vista, estrenada en los últimos [Semillas.VENTANA_DIAS] días contando hoy; lo más reciente
 * primero. Casos en `compartido/temporadas.json`.
 */
object TemporadaNueva {
    fun calcular(series: List<SerieEstrenos>, hoy: LocalDate): List<Estreno> =
        siguientes(series).filter { it.fecha in hoy.minusDays(Semillas.VENTANA_DIAS - 1L)..hoy }.sortedByDescending { it.fecha }
}

/** Los próximos estrenos del Inicio del móvil: la misma temporada siguiente, con fecha después de hoy; lo más cercano primero. */
object ProximosEstrenos {
    fun calcular(series: List<SerieEstrenos>, hoy: LocalDate): List<Estreno> =
        siguientes(series).filter { it.fecha > hoy }.sortedBy { it.fecha }
}

/**
 * «Episodios de esta semana» sin el calendario de Trakt (con SIMKL): el próximo episodio de TMDB de las series que se
 * siguen, con la regla común de `:cerebro`. Un episodio 1 que ya sale como temporada nueva no se repite. TMDB da el
 * día y no la hora: la emisión se apunta a medianoche de Madrid y sin hora.
 */
object SemanaDeTmdb {
    private val ZONA: ZoneId get() = RegionEnUso.actual.zona

    fun calcular(series: List<SerieEstrenos>, hoy: LocalDate): List<EpisodioSemana> {
        val seguidas = series.map { SerieSeguida(it.titulo, it.titulo.clave, it.ultimaTemporadaVista, it.proximo) }
        val nuevas = TemporadaNueva.calcular(series, hoy).mapTo(HashSet()) { it.titulo.clave to it.temporada }
        return EpisodiosSemana.sinTemporadaNueva(EpisodiosSemana.calcular(seguidas, hoy), nuevas).map { e ->
            EpisodioSemana(e.titulo, Episodio(e.proximo.temporada, e.proximo.episodio, null, null), e.proximo.fecha.atStartOfDay(ZONA).toInstant(), conHora = false)
        }
    }
}

private fun siguientes(series: List<SerieEstrenos>): List<Estreno> = series.mapNotNull { serie ->
    if (serie.ultimaTemporadaVista <= 0) return@mapNotNull null
    val siguiente = serie.ultimaTemporadaVista + 1
    serie.estrenos[siguiente]?.let { Estreno(serie.titulo, siguiente, it) }
}
