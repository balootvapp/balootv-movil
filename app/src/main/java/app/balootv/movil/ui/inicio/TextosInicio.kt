package app.balootv.movil.ui.inicio

import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.cerebro.inicio.EpisodiosSemana
import app.balootv.cerebro.inicio.TextoEstreno
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.dominio.EpisodioSemana
import app.balootv.movil.dominio.EpisodioTele
import app.balootv.movil.dominio.Estreno
import app.balootv.movil.dominio.Inicio
import app.balootv.movil.dominio.SeguirViendo
import app.balootv.movil.ui.ficha.fechaEpisodio
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Los textos de Inicio, puros para probarlos en JVM. Las horas, en Madrid. */

private val ZONA: ZoneId get() = RegionEnUso.actual.zona
private val HORA: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** «hace 5 min», «hace 2 h», «hace 3 días»; un reloj que va por detrás es «hace un momento». */
fun haceCuanto(desde: Instant, ahora: Instant): String {
    val pasado = Duration.between(desde, ahora)
    return when {
        pasado.toHours() < 1 -> Frases.formatos.haceMinutos(pasado.toMinutes())
        pasado.toDays() < 1 -> Frases.formatos.haceHoras(pasado.toHours())
        else -> Frases.formatos.haceDias(pasado.toDays())
    }
}

/** La banda de Inicio sin red. */
fun bandaSinConexion(actualizadoEn: Instant, ahora: Instant): String =
    Frases.inicio.sinConexionActualizado(haceCuanto(actualizadoEn, ahora))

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
    else -> Frases.inicio.nadaAMedias to false
}

/**
 * Cuándo sale el siguiente episodio de una serie, si aún no ha salido: «Se estrena el 8 ene», con el año si es otro, u «Hoy». Null
 * si ya se puede ver.
 */
fun estrenoDelSiguiente(episodio: EpisodioTele, ahora: Instant): String? = TextoEstreno.de(episodio.emision, ahora, ZONA)

/** Lo que se lee en la tarjeta del siguiente episodio: «T1 · E3» o «T1 · E3 · Se estrena el 8 ene». */
fun detalleSiguiente(episodio: EpisodioTele, ahora: Instant): String = listOfNotNull(episodio.etiqueta, estrenoDelSiguiente(episodio, ahora)).joinToString(" · ")

/** Lo mismo entero, para TalkBack. */
fun descripcionSiguiente(episodio: EpisodioTele, ahora: Instant): String =
    listOfNotNull(SeguirViendo.siguiente(episodio.etiqueta), estrenoDelSiguiente(episodio, ahora)).joinToString(" · ")

fun diaCorto(emision: Instant): String = Frases.formatos.diasCortos[emision.atZone(ZONA).dayOfWeek.ordinal]

fun diaDelMes(emision: Instant): String = emision.atZone(ZONA).dayOfMonth.toString()

/** «Separación · 2x05». */
fun tituloSemana(semana: EpisodioSemana): String = "${semana.titulo.titulo} · ${semana.ensenado.etiqueta}"

/** «Apple TV+ · 09:00», o solo la hora si no se sabe dónde sale. Sin hora (viene de TMDB), dónde sale o el día: «Mañana». */
fun pieSemana(semana: EpisodioSemana, hoy: LocalDate = LocalDate.now(ZONA)): String {
    if (!semana.conHora) {
        return semana.titulo.plataformas.firstOrNull()?.nombre ?: EpisodiosSemana.dia(semana.emision.atZone(ZONA).toLocalDate(), hoy)
    }
    val hora = HORA.format(semana.emision.atZone(ZONA))
    return semana.titulo.plataformas.firstOrNull()?.let { "${it.nombre} · $hora" } ?: hora
}

/** «T3 · 14 de marzo»: la temporada (numeración de TMDB, que para las que salen aquí es la de la tele) y el día. */
fun detalleEstreno(estreno: Estreno): String =
    Frases.inicio.estreno(estreno.temporada, Frases.formatos.diaYMes(estreno.fecha.dayOfMonth, estreno.fecha.monthValue))

/** «mañana», «en 12 días», «en 1 mes», «en 4 meses» (un mes son 30 días). */
fun cuantoFalta(fecha: LocalDate, hoy: LocalDate): String {
    val dias = ChronoUnit.DAYS.between(hoy, fecha)
    return if (dias <= 30) Frases.formatos.enDias(dias) else Frases.formatos.enMeses((dias / 30))
}
