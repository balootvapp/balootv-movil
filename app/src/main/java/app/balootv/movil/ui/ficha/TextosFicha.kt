package app.balootv.movil.ui.ficha

import app.balootv.movil.dominio.EnCurso
import app.balootv.movil.dominio.EpisodioTele
import app.balootv.movil.dominio.Generos
import app.balootv.movil.dominio.PeliculaSaga
import app.balootv.movil.dominio.Plataforma
import app.balootv.movil.dominio.TerminaALas
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.ui.componentes.Pregunta
import app.balootv.movil.ui.componentes.PreguntaMarcarSerieVista
import app.balootv.movil.ui.componentes.PreguntaQuitarSerieVista
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import kotlin.math.roundToInt

/**
 * Los textos de la ficha, puros para probarlos en JVM. Con los iconos,
 * en pantalla va lo corto y lo largo se queda para TalkBack.
 */

/** «IMDb 8,2», la píldora amarilla de la tele, con coma decimal y sin depender del idioma del aparato; null sin nota. */
fun notaImdb(nota: Float?): String? {
    val valor = nota?.takeIf { it > 0f } ?: return null
    val decimas = (valor * 10).roundToInt()
    return "IMDb ${decimas / 10},${decimas % 10}"
}

/**
 * Lo de después de la nota, como la meta de la tele (`TextosFicha.meta`): el año, los géneros (C9) y las
 * temporadas. Sin «Película» ni «Serie»; la escena de los créditos va en su icono.
 */
fun metaFicha(titulo: Titulo): String = listOfNotNull(
    titulo.anio?.toString(),
    Generos.linea(titulo.generos.orEmpty()),
    titulo.temporadas?.takeIf { titulo.tipo == Tipo.SERIE && it > 0 }?.let { if (it == 1) "1 temporada" else "$it temporadas" },
).joinToString(" · ")

/**
 * «Termina a las» partido para los iconos: [medida], lo que dura o lo que queda («24 min»); [hora], la de la bandera
 * (null si queda menos de un minuto, como C4); [progreso], la barra si está a medias; [descripcion], el texto de C4
 * entero, para TalkBack.
 */
data class Termina(val medida: String, val hora: String?, val progreso: Float?, val descripcion: String)

/** Debajo de cada cartel de la saga, el año; sin año, nada. Lo visto va en el cartel, con ✓, como en la tele. */
fun pieSaga(parte: PeliculaSaga): String? = parte.titulo.anio?.toString()

/**
 * «Termina a las» (C4) bajo los datos de la ficha. Película: lo que queda si está en Seguir viendo ([enCurso]); si no,
 * su duración. Serie: el episodio [elegido], con lo que queda si es el de a medias ([enCursoTele], en la numeración de
 * la tele); sin elegir, el de a medias; sin nada, null: el que toca lo decide la tele. A medias es lo que la tele
 * reanuda ([EnCurso.empezado]); lo demás, entero. Un episodio a medias del que no se sabe la duración no dice nada: la
 * media de la serie no vale.
 */
fun lineaTermina(
    titulo: Titulo, enCurso: EnCurso?, elegido: EpisodioTele?, enCursoTele: Pair<Int, Int>?, ahora: LocalTime,
    /** Lo que dura el episodio a medias según la ficha (lo que dice la lista de episodios); manda sobre lo de la cuenta. */
    duracionEnCurso: Int? = null,
): Termina? {
    val aMedias = enCurso?.takeIf { it.empezado() }
    fun entero(minutos: Int?): Termina? {
        val duracion = minutos?.takeIf { it > 0 } ?: return null
        val descripcion = TerminaALas.texto(duracion, null, ahora) ?: return null
        return Termina(TerminaALas.duracion(duracion), TerminaALas.hora(TerminaALas.fin(duracion, ahora)), null, descripcion)
    }
    // Empezado pero sin duración conocida: nada, nunca «0 min» ni la duración entera.
    fun queda(enCurso: EnCurso): Termina? {
        val minutos = enCurso.restanteMin() ?: return null
        val descripcion = TerminaALas.texto(null, minutos, ahora) ?: return null
        if (minutos < 1) return Termina("menos de 1 min", null, enCurso.progreso, descripcion)
        return Termina(TerminaALas.duracion(minutos), TerminaALas.hora(TerminaALas.fin(minutos, ahora)), enCurso.progreso, descripcion)
    }
    return when {
        titulo.tipo == Tipo.PELICULA && aMedias == null -> entero(titulo.duracionMin)
        // La duración de la ficha manda sobre la de Trakt.
        titulo.tipo == Tipo.PELICULA -> queda(aMedias!!.copy(titulo = titulo.takeIf { it.duracionMin != null } ?: aMedias.titulo))
        elegido != null && (aMedias == null || enCursoTele != elegido.temporada to elegido.numero) -> entero(elegido.duracionMin)
        aMedias != null -> queda(aMedias.conDuracionDeFicha(duracionEnCurso))
        else -> null
    }
}

/**
 * El episodio que pone «Reproducir» en una serie: el elegido; si no, el que está a medias; si no, el primero sin ver
 * de la temporada abierta; si no, su primero. Null en una película o sin episodios.
 */
fun episodioQueToca(titulo: Titulo, e: EstadoEpisodios): EpisodioTele? {
    if (titulo.tipo != Tipo.SERIE) return null
    e.elegido?.let { return it }
    e.enCurso?.let { (t, n) -> e.episodios.firstOrNull { it.temporada == t && it.numero == n }?.let { return it } }
    return e.episodios.firstOrNull { (it.temporada to it.numero) !in e.vistos } ?: e.episodios.firstOrNull()
}

/**
 * Bajo «Reproducir»: el episodio que pondrá, o por qué no se puede. Con [sinEpisodios] (Cinemeta no los ha dado), se
 * manda a «Reintentar» de Episodios. Mientras llegan, nada: va el hueco de [cargandoEpisodioReproducir].
 */
fun textoBotonReproducir(titulo: Titulo, episodio: EpisodioTele?, puede: Boolean, sinEpisodios: Boolean = false): String? = when {
    titulo.ids.imdb == null -> "Falta su ficha de IMDb para buscarla"
    titulo.tipo == Tipo.SERIE && episodio == null && sinEpisodios -> "Sin la lista de episodios: Reintentar, abajo"
    titulo.tipo == Tipo.SERIE && episodio == null -> null
    !puede -> null
    episodio != null -> episodio.etiqueta + (episodio.nombre?.let { " · $it" } ?: "")
    else -> null
}

/**
 * ¿Bajo «Reproducir» va el hueco de lo que viene (Cristal §9.11, sin «Cargando…»)? En una serie con IMDb mientras
 * llega la lista de episodios.
 */
fun cargandoEpisodioReproducir(titulo: Titulo, episodio: EpisodioTele?, sinEpisodios: Boolean = false): Boolean =
    titulo.ids.imdb != null && titulo.tipo == Tipo.SERIE && episodio == null && !sinEpisodios

/** Bajo el nombre de un episodio, lo que se sepa; [sale], si aún no se ha emitido (lleva el calendario delante). */
data class PieEpisodio(val texto: String, val sale: Boolean)

/** «23 oct 2026 · 24 min»; null si no se sabe nada. Lo de a medias lo dice la barra, como en la tele. */
fun pieEpisodio(episodio: EpisodioTele, hoy: LocalDate): PieEpisodio? {
    val texto = listOfNotNull(fechaEpisodio(episodio.emision, hoy), episodio.duracionMin?.let { "$it min" })
        .joinToString(" · ").ifEmpty { return null }
    return PieEpisodio(texto, sale = episodio.emision?.let(::dia)?.isAfter(hoy) == true)
}

/**
 * [texto] («30 oct 2026 · 62 min») para que, si no cabe en un renglón, salte solo por el punto: cada trozo va entero
 * («30 oct 2026 ·» y debajo «62 min»), nunca «min» solo.
 */
fun sinPartirTrozos(texto: String): String = texto.split(" · ").joinToString(" · ") { it.replace(' ', '\u00A0') }

// A mano y no con DateTimeFormatter: según la versión de Android, los meses cortos llevan punto («oct.») o no.
private val MESES = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sept", "oct", "nov", "dic")

/** El día del estreno como lo lee la tele: Cinemeta lo da a medianoche UTC, así que vale la fecha en UTC. */
private fun dia(emision: Instant): LocalDate = emision.atZone(ZoneOffset.UTC).toLocalDate()

/**
 * Fecha de estreno de un episodio: «8 ene 2021», «Hoy» o, sin emitir, «6 nov» (el calendario de delante dice que sale
 * ese día); null si no se sabe.
 */
fun fechaEpisodio(emision: Instant?, hoy: LocalDate): String? {
    val fecha = emision?.let(::dia) ?: return null
    val diaMes = "${fecha.dayOfMonth} ${MESES[fecha.monthValue - 1]}"
    return when {
        fecha == hoy -> "Hoy"
        fecha.isAfter(hoy) && fecha.year == hoy.year -> diaMes
        else -> "$diaMes ${fecha.year}"
    }
}

/** Año de cada temporada (el de su primer episodio), como la tele; los especiales mezclan años y no lo llevan. */
fun aniosTemporada(episodios: List<EpisodioTele>): Map<Int, String> = episodios
    .filter { it.temporada > 0 }
    .mapNotNull { e -> e.emision?.let { e.temporada to dia(it) } }
    .groupBy({ it.first }, { it.second })
    .mapValues { (_, fechas) -> fechas.min().year.toString() }

/** «Temporada 4 · 2026», o sin año si no se sabe; la 0 son los especiales. */
fun nombreTemporada(temporada: Int, anios: Map<Int, String>): String =
    (if (temporada > 0) "Temporada $temporada" else "Especiales") + (anios[temporada]?.let { " · $it" } ?: "")

/** «Disponible en España en Netflix, HBO Max y Filmin», en el orden de la tele; null si no está en ninguna. */
fun disponibleEn(plataformas: List<Plataforma>): String? {
    if (plataformas.isEmpty()) return null
    val nombres = plataformas.map { it.nombre }
    val lista = if (nombres.size == 1) nombres.single() else nombres.dropLast(1).joinToString(", ") + " y " + nombres.last()
    return "Disponible en España en $lista"
}

/** Si el título está en lo visto de la cuenta (con lo marcado en el móvil que aún no ha subido): lo mismo que la marca de los carteles. */
fun estaVisto(titulo: Titulo, vistos: Set<String>): Boolean = titulo.clave in vistos

/** El botón de la ficha dice lo que ya pasó: «Vista» si lo está. */
fun textoBotonVisto(visto: Boolean): String = if (visto) "Vista" else "Visto"

/**
 * Lo que se pregunta antes de pulsar «Visto» o «Vista» en la ficha: en una película nada (es de ida y vuelta, sin
 * perder nada); en una serie siempre, porque toca todos sus episodios en la cuenta y quitarlos borra sus fechas.
 */
fun preguntaBotonVisto(tipo: Tipo, vista: Boolean): Pregunta? = when {
    tipo == Tipo.PELICULA -> null
    vista -> PreguntaQuitarSerieVista
    else -> PreguntaMarcarSerieVista
}

/** Igual que [textoBotonVisto]: «Apuntada» si ya está en Mi lista (pulsarlo la quita), «Apuntar» si no. */
fun textoBotonApuntar(apuntada: Boolean): String = if (apuntada) "Apuntada" else "Apuntar"

/** Lo que se dice al tocar Visto o Apuntar sin cuenta (o con la sesión cerrada): el título y la frase de la hoja. */
fun avisoSinCuenta(aviso: AvisoTrakt): Pair<String, String> = when (aviso) {
    AvisoTrakt.SIN_VINCULAR -> "Hace falta una cuenta" to
        "Para marcar vistos y apuntar títulos, vincula Trakt o SIMKL en Ajustes. Son gratis y guardan lo tuyo en todos tus dispositivos."
    AvisoTrakt.CADUCADA -> "Se ha cerrado la sesión" to
        "Tu cuenta ya no está vinculada. Vuelve a vincularla en Ajustes para marcar vistos y apuntar títulos."
}
