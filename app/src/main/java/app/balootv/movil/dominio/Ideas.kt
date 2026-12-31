package app.balootv.movil.dominio

import app.balootv.cerebro.idioma.RegionEnUso
import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Un título del que solo importa reconocerlo: lo visto y lo de la watchlist. */
@Serializable
data class Marca(val tipo: Tipo, val ids: Ids)

/** «Porque viste»: lo último visto de una clase (película o serie) y lo que Trakt dice que se le parece. */
@Serializable
data class Semilla(val titulo: Titulo, val relacionados: List<Titulo>)

/**
 * Lo que entra en Ideas. Cada fila trae películas y series mezcladas en el orden de Trakt, unas detrás de otras;
 * [vistos] son las películas vistas y las series empezadas o terminadas, y [enLista], la watchlist
 * (las de Trakt y las del móvil que aún no han subido).
 */
@Serializable
data class EntradaIdeas(
    val paraTi: List<Titulo>,
    val porqueViste: List<Semilla>,
    val estaSemana: List<Titulo>,
    val esteMes: List<Titulo>,
    val vistos: List<Marca>,
    val enLista: List<Marca>,
    /** Sin Trakt: la `HistorialCuenta.huella` de lo visto con que se hicieron; si cambia, se rehacen. */
    val huella: String? = null,
)

sealed interface ClaseFila {
    /** [temporadas]: por `Titulo.clave`, la temporada estrenada (numeración de TMDB). */
    data class TemporadaNueva(val temporadas: Map<String, Int>) : ClaseFila
    data object ParaTi : ClaseFila
    data class PorqueViste(val titulo: Titulo) : ClaseFila
    data object EstaSemana : ClaseFila
    data object EsteMes : ClaseFila
    /** La fila de temporada de Películas, solo en sus fechas; [nombre], el de la fila («Películas de Navidad»). */
    data class DeTemporada(val nombre: String) : ClaseFila
}

data class FilaIdeas(val clase: ClaseFila, val titulos: List<Titulo>)

enum class FiltroIdeas { Todo, Peliculas, Series }

enum class Periodo { DIA, SEMANA }

/** Las filas de Ideas a partir de lo que dio Trakt. Puro: lo prueban `IdeasTest` y `RepositorioIdeasTest`. */
object Ideas {

    /** Cada cuánto se pide Ideas a Trakt otra vez (por si se prefiere semana). */
    val REFRESCO = Periodo.DIA

    const val MAXIMO_POR_FILA = 10
    const val MINIMO_POR_FILA = 4

    private val ZONA: ZoneId get() = RegionEnUso.actual.zona

    /**
     * Contrato C2 (casos en `compartido/filas.json`). Fuera lo visto (lo apuntado en Mi lista se queda); cada título en la primera
     * fila donde salga (ParaTi → PorqueViste → EstaSemana → EsteMes), contando solo lo que de verdad se enseña: lo que
     * no cabe en una fila, o una fila que no sale, puede salir más abajo. Como mucho [maximo] por fila; con menos de
     * [MINIMO_POR_FILA], la fila no sale. Delante, [temporadaNueva] (C3): series vistas, así que sin quitar lo visto,
     * con una basta y sus series cuentan como mostradas.
     */
    fun componer(
        entrada: EntradaIdeas,
        filtro: FiltroIdeas,
        maximo: Int = MAXIMO_POR_FILA,
        temporadaNueva: List<Estreno> = emptyList(),
    ): List<FilaIdeas> {
        // Mi lista no saca un título de sus filas: solo lo visto.
        val fuera = entrada.vistos.flatMapTo(HashSet()) { claves(it.tipo, it.ids) }
        val mostrados = HashSet<String>()
        val nueva = if (filtro == FiltroIdeas.Peliculas) emptyList() else temporadaNueva.take(maximo)
        val primera = nueva.takeIf { it.isNotEmpty() }?.let { estrenos ->
            estrenos.forEach { mostrados += claves(it.titulo.tipo, it.titulo.ids) }
            FilaIdeas(ClaseFila.TemporadaNueva(estrenos.associate { it.titulo.clave to it.temporada }), estrenos.map { it.titulo })
        }
        val filas = listOf(ClaseFila.ParaTi to entrada.paraTi) +
            entrada.porqueViste.map { ClaseFila.PorqueViste(it.titulo) to it.relacionados } +
            listOf(ClaseFila.EstaSemana to entrada.estaSemana, ClaseFila.EsteMes to entrada.esteMes)
        return listOfNotNull(primera) + filas.mapNotNull { (clase, titulos) ->
            val libres = titulos
                .filter { titulo -> claves(titulo.tipo, titulo.ids).none { it in fuera || it in mostrados } }
                .distinctBy { it.clave }
            val elegidos = filtrar(libres, filtro).take(maximo)
            if (elegidos.size < MINIMO_POR_FILA) return@mapNotNull null
            elegidos.forEach { mostrados += claves(it.tipo, it.ids) }
            FilaIdeas(clase, elegidos)
        }
    }

    /**
     * Contrato C2: «Para ti» en un orden fijo de [hoy], el mismo en el móvil y en la tele aunque Trakt devuelva
     * sus recomendaciones en otro orden en cada llamada; cambia cada día. Sin id de Trakt, al final y en su orden. Sin
     * Trakt (SIMKL), por el id de TMDB ([orden]), como la tele sin cuenta.
     */
    fun ordenDelDia(titulos: List<Titulo>, hoy: LocalDate, orden: (Ids) -> Int? = Ids::trakt): List<Titulo> {
        val (con, sin) = titulos.partition { orden(it.ids) != null }
        return con.sortedBy { Math.floorMod("$hoy|${orden(it.ids)}".hashCode(), Int.MAX_VALUE) } + sin
    }

    /** Si lo guardado es de otro día (o semana) de Madrid que [ahora]; sin nada guardado, sí. */
    fun hayQueRefrescar(ahora: Instant, refrescadaEn: Instant?, periodo: Periodo = REFRESCO): Boolean {
        refrescadaEn ?: return true
        return inicioDelPeriodo(ahora, periodo) != inicioDelPeriodo(refrescadaEn, periodo)
    }

    private fun inicioDelPeriodo(instante: Instant, periodo: Periodo) = instante.atZone(ZONA).toLocalDate().let {
        when (periodo) {
            Periodo.DIA -> it
            Periodo.SEMANA -> it.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        }
    }

    private fun filtrar(titulos: List<Titulo>, filtro: FiltroIdeas): List<Titulo> = when (filtro) {
        FiltroIdeas.Peliculas -> titulos.filter { it.tipo == Tipo.PELICULA }
        FiltroIdeas.Series -> titulos.filter { it.tipo == Tipo.SERIE }
        FiltroIdeas.Todo -> intercalar(titulos.filter { it.tipo == Tipo.PELICULA }, titulos.filter { it.tipo == Tipo.SERIE })
    }

    private fun intercalar(a: List<Titulo>, b: List<Titulo>): List<Titulo> =
        (0 until maxOf(a.size, b.size)).flatMap { listOfNotNull(a.getOrNull(it), b.getOrNull(it)) }

    /** Un título se reconoce por su id de TMDB o por el de Trakt: lo que llega de Trakt no siempre trae los dos. */
    private fun claves(tipo: Tipo, ids: Ids): List<String> =
        listOfNotNull(ids.tmdb?.let { "${tipo.name}:tmdb:$it" }, ids.trakt?.let { "${tipo.name}:trakt:$it" })
}
