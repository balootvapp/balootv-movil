package app.balootv.movil.ui.historial

import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.dominio.Episodio
import app.balootv.movil.dominio.FiltroIdeas
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

private val ZONA: ZoneId get() = RegionEnUso.actual.zona

/** «Octubre de 2026». */
fun nombreMes(mes: YearMonth): String = Frases.formatos.mesYAnio(mes.monthValue, mes.year)

/** «31 oct». */
fun diaYMes(dia: LocalDate): String = Frases.formatos.diaMes(dia.dayOfMonth, dia.monthValue)

/** «22:14», en Madrid. */
fun hora(cuando: Instant): String {
    val enMadrid = cuando.atZone(ZONA)
    return "%02d:%02d".format(enMadrid.hour, enMadrid.minute)
}

/** «31 oct · 22:14». */
fun diaYHora(cuando: Instant): String = "${diaYMes(cuando.atZone(ZONA).toLocalDate())} · ${hora(cuando)}"

/** «3 episodios». */
fun cuantosEpisodios(n: Int): String = Frases.ficha.episodios(n)

/** «T2 · E7 · Nombre», o solo «T2 · E7» sin nombre. */
fun lineaEpisodio(episodio: Episodio): String =
    episodio.nombre?.takeIf { it.isNotBlank() }?.let { "${episodio.etiqueta} · $it" } ?: episodio.etiqueta

/** Lo que dice la lista cuando el filtro o la búsqueda no dejan nada. */
fun textoSinResultados(filtro: FiltroIdeas, busqueda: String): String = when {
    busqueda.isNotBlank() -> Frases.historial.nadaCon(busqueda.trim())
    filtro == FiltroIdeas.Peliculas -> Frases.historial.sinPeliculas
    filtro == FiltroIdeas.Series -> Frases.historial.sinSeries
    else -> Frases.historial.nadaPorAqui
}
