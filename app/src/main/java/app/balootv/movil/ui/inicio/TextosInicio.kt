package app.balootv.movil.ui.inicio

import app.balootv.cerebro.inicio.EpisodiosSemana
import app.balootv.movil.dominio.EpisodioSemana
import app.balootv.movil.dominio.Estreno
import app.balootv.movil.dominio.Inicio
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Los textos de Inicio, puros para probarlos en JVM. Las horas, en Madrid. */

private val MADRID: ZoneId = ZoneId.of("Europe/Madrid")
private val HORA: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** Sin depender del idioma del aparato: lunes a domingo, como en el lienzo. */
private val DIAS = listOf("lun", "mar", "mié", "jue", "vie", "sáb", "dom")

/** «hace 5 min», «hace 2 h», «hace 3 días»; un reloj que va por detrás es «hace un momento». */
fun haceCuanto(desde: Instant, ahora: Instant): String {
    val pasado = Duration.between(desde, ahora)
    return when {
        pasado.toMinutes() < 1 -> "hace un momento"
        pasado.toHours() < 1 -> "hace ${pasado.toMinutes()} min"
        pasado.toDays() < 1 -> "hace ${pasado.toHours()} h"
        pasado.toDays() == 1L -> "hace 1 día"
        else -> "hace ${pasado.toDays()} días"
    }
}

/** La banda de Inicio sin red. */
fun bandaSinConexion(actualizadoEn: Instant, ahora: Instant): String =
    "Sin conexión · actualizado ${haceCuanto(actualizadoEn, ahora)}"

/**
 * La banda «Sin conexión» del Inicio: la de Seguir viendo si se quedó sin red y, si no la hay (nada a medias), la de las
 * recomendaciones. null con red.
 */
fun bandaSinConexion(inicio: Inicio?, ideas: EstadoIdeas, ahora: Instant): String? {
    val desde = inicio?.takeIf { it.sinConexion }?.actualizadoEn ?: (ideas as? EstadoIdeas.Datos)?.sinConexionDesde
    return desde?.let { bandaSinConexion(it, ahora) }
}

/** El Inicio sin nada a medias ni recomendaciones: qué se dice y si lleva «Reintentar» (cuando falló algo). */
fun vacioInicio(ideas: EstadoIdeas): Pair<String, Boolean> = when (ideas) {
    is EstadoIdeas.Error -> ideas.mensaje to true
    else -> "Todavía no hay nada a medias. Lo que empieces a ver aparecerá aquí." to false
}

fun diaCorto(emision: Instant): String = DIAS[emision.atZone(MADRID).dayOfWeek.ordinal]

fun diaDelMes(emision: Instant): String = emision.atZone(MADRID).dayOfMonth.toString()

/** «Separación · 2x05». */
fun tituloSemana(semana: EpisodioSemana): String = "${semana.titulo.titulo} · ${semana.ensenado.etiqueta}"

/** «Apple TV+ · 09:00», o solo la hora si no se sabe dónde sale. Sin hora (viene de TMDB), dónde sale o el día: «Mañana». */
fun pieSemana(semana: EpisodioSemana, hoy: LocalDate = LocalDate.now(MADRID)): String {
    if (!semana.conHora) {
        return semana.titulo.plataformas.firstOrNull()?.nombre ?: EpisodiosSemana.dia(semana.emision.atZone(MADRID).toLocalDate(), hoy)
    }
    val hora = HORA.format(semana.emision.atZone(MADRID))
    return semana.titulo.plataformas.firstOrNull()?.let { "${it.nombre} · $hora" } ?: hora
}

private val MESES = listOf(
    "enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre",
)

/** «T3 · 14 de marzo»: la temporada (numeración de TMDB, que para las que salen aquí es la de la tele) y el día. */
fun detalleEstreno(estreno: Estreno): String =
    "T${estreno.temporada} · ${estreno.fecha.dayOfMonth} de ${MESES[estreno.fecha.monthValue - 1]}"

/** «mañana», «en 12 días», «en 1 mes», «en 4 meses» (un mes son 30 días). */
fun cuantoFalta(fecha: LocalDate, hoy: LocalDate): String {
    val dias = ChronoUnit.DAYS.between(hoy, fecha)
    return when {
        dias <= 1 -> "mañana"
        dias <= 30 -> "en $dias días"
        dias < 60 -> "en 1 mes"
        else -> "en ${dias / 30} meses"
    }
}
