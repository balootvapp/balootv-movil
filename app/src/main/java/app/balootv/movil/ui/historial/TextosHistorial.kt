package app.balootv.movil.ui.historial

import app.balootv.movil.dominio.Episodio
import app.balootv.movil.dominio.FiltroIdeas
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

private val MADRID: ZoneId = ZoneId.of("Europe/Madrid")

private val MESES = listOf(
    "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre",
)
private val MESES_CORTOS = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")

/** «Octubre de 2026». */
fun nombreMes(mes: YearMonth): String = "${MESES[mes.monthValue - 1]} de ${mes.year}"

/** «31 oct». */
fun diaYMes(dia: LocalDate): String = "${dia.dayOfMonth} ${MESES_CORTOS[dia.monthValue - 1]}"

/** «22:14», en Madrid. */
fun hora(cuando: Instant): String {
    val enMadrid = cuando.atZone(MADRID)
    return "%02d:%02d".format(enMadrid.hour, enMadrid.minute)
}

/** «31 oct · 22:14». */
fun diaYHora(cuando: Instant): String = "${diaYMes(cuando.atZone(MADRID).toLocalDate())} · ${hora(cuando)}"

/** «3 episodios». */
fun cuantosEpisodios(n: Int): String = if (n == 1) "1 episodio" else "$n episodios"

/** «T2 · E7 · Nombre», o solo «T2 · E7» sin nombre. */
fun lineaEpisodio(episodio: Episodio): String =
    episodio.nombre?.takeIf { it.isNotBlank() }?.let { "${episodio.etiqueta} · $it" } ?: episodio.etiqueta

/** Lo que dice la lista cuando el filtro o la búsqueda no dejan nada. */
fun textoSinResultados(filtro: FiltroIdeas, busqueda: String): String = when {
    busqueda.isNotBlank() -> "Nada con «${busqueda.trim()}» en tu historial"
    filtro == FiltroIdeas.Peliculas -> "Todavía no has visto ninguna película"
    filtro == FiltroIdeas.Series -> "Todavía no has visto ninguna serie"
    else -> "Nada por aquí"
}
