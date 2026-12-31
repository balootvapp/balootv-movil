package app.balootv.movil.dominio

import app.balootv.cerebro.historial.HistorialPorMeses
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Una vez que se vio algo (`sync/history`); [id] es el de Trakt para esa vez. [episodio] es null en las películas. */
data class EntradaHistorial(val id: Long, val titulo: Titulo, val episodio: Episodio?, val vistoEn: Instant)

/** Un mes del historial (de Madrid), con sus filas de la más reciente a la más antigua. */
data class MesHistorial(val mes: YearMonth, val filas: List<FilaHistorial>)

sealed interface FilaHistorial {
    val titulo: Titulo

    data class Pelicula(val entrada: EntradaHistorial) : FilaHistorial {
        override val titulo: Titulo get() = entrada.titulo
    }

    /** Los episodios de una serie vistos el mismo [dia] de Madrid, del más reciente al más antiguo; uno solo también. */
    data class Episodios(val serie: Titulo, val dia: LocalDate, val entradas: List<EntradaHistorial>) : FilaHistorial {
        override val titulo: Titulo get() = serie
    }
}

/** El historial por meses para la pantalla de Historial, con las reglas comunes de [HistorialPorMeses]. Lo prueba `HistorialTest`. */
object Historial {

    fun agrupar(entradas: List<EntradaHistorial>, filtro: FiltroIdeas, busqueda: String, zona: ZoneId): List<MesHistorial> =
        HistorialPorMeses.agrupar(
            entradas,
            { HistorialPorMeses.Vez(it.id, it.titulo.clave, it.titulo.titulo, it.titulo.tipo == Tipo.SERIE, it.episodio != null, it.vistoEn) },
            series = when (filtro) {
                FiltroIdeas.Todo -> null
                FiltroIdeas.Peliculas -> false
                FiltroIdeas.Series -> true
            },
            busqueda, zona,
        ).map { mes ->
            MesHistorial(
                mes.mes,
                mes.filas.map { f ->
                    if (f.episodios) FilaHistorial.Episodios(f.veces.first().titulo, f.dia, f.veces) else FilaHistorial.Pelicula(f.veces.single())
                },
            )
        }
}
