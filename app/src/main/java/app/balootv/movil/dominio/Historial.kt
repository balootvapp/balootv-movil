package app.balootv.movil.dominio

import java.text.Normalizer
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

/** El historial por meses para la pantalla de Historial. Puro: lo prueba `HistorialTest`. */
object Historial {

    fun agrupar(entradas: List<EntradaHistorial>, filtro: FiltroIdeas, busqueda: String, zona: ZoneId): List<MesHistorial> {
        val buscada = normalizar(busqueda)
        val filas = mutableListOf<FilaHistorial>()
        // La fila de cada serie y día va donde su episodio más reciente, aunque entre medias se viera otra cosa.
        val dondeVa = mutableMapOf<Pair<String, LocalDate>, Int>()
        entradas
            .filter {
                when (filtro) {
                    FiltroIdeas.Todo -> true
                    FiltroIdeas.Peliculas -> it.titulo.tipo == Tipo.PELICULA
                    FiltroIdeas.Series -> it.titulo.tipo == Tipo.SERIE
                }
            }
            .filter { buscada.isEmpty() || buscada in normalizar(it.titulo.titulo) }
            .sortedWith(compareByDescending<EntradaHistorial> { it.vistoEn }.thenByDescending { it.id })
            .forEach { entrada ->
                if (entrada.episodio == null) {
                    filas += FilaHistorial.Pelicula(entrada)
                    return@forEach
                }
                val dia = entrada.vistoEn.atZone(zona).toLocalDate()
                val clave = entrada.titulo.clave to dia
                val indice = dondeVa[clave]
                if (indice != null) {
                    val fila = filas[indice] as FilaHistorial.Episodios
                    filas[indice] = fila.copy(entradas = fila.entradas + entrada)
                } else {
                    dondeVa[clave] = filas.size
                    filas += FilaHistorial.Episodios(entrada.titulo, dia, listOf(entrada))
                }
            }
        return filas
            .groupBy { YearMonth.from(diaDe(it, zona)) }
            .map { (mes, deEseMes) -> MesHistorial(mes, deEseMes) }
    }

    private fun diaDe(fila: FilaHistorial, zona: ZoneId): LocalDate = when (fila) {
        is FilaHistorial.Pelicula -> fila.entrada.vistoEn.atZone(zona).toLocalDate()
        is FilaHistorial.Episodios -> fila.dia
    }

    /** Sin mayúsculas ni tildes, para buscar «pelicula» y encontrar «Película». */
    private fun normalizar(texto: String): String =
        Normalizer.normalize(texto.trim().lowercase(), Normalizer.Form.NFD).replace(MARCAS, "")

    private val MARCAS = Regex("\\p{M}+")
}
