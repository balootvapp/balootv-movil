package app.balootv.movil.ui.ficha

import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.cerebro.inicio.DiaDeEmision
import app.balootv.cerebro.inicio.TextoEstreno
import app.balootv.cerebro.textos.Frases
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
import kotlin.math.roundToInt

/**
 * Los textos de la ficha, puros para probarlos en JVM. Con los iconos,
 * en pantalla va lo corto y lo largo se queda para TalkBack.
 */

/** «IMDb 8,2», la píldora amarilla de la tele, con coma decimal y sin depender del idioma del aparato; null sin nota. */
fun notaImdb(nota: Float?): String? {
    val valor = nota?.takeIf { it > 0f } ?: return null
    return Frases.ficha.notaImdb(valor)
}

/**
 * Lo de después de la nota, como la meta de la tele (`TextosFicha.meta`): el año, los géneros (C9) y las
 * temporadas. Sin «Película» ni «Serie»; la escena de los créditos va en su icono.
 */
fun metaFicha(titulo: Titulo): String = listOfNotNull(
    titulo.anio?.toString(),
    Generos.linea(titulo.generos.orEmpty()),
    titulo.temporadas?.takeIf { titulo.tipo == Tipo.SERIE && it > 0 }?.let(Frases.ficha::temporadas),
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
        if (minutos < 1) return Termina(Frases.formatos.menosDeUnMinuto, null, enCurso.progreso, descripcion)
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
 * La pausa de Inicio ([enCurso]) que vale para [lineaTermina]. En una serie con la lista ya cargada, solo si la ficha tiene un
 * episodio a medias: si no, es de uno ya terminado aquí o que no está en la lista, y el botón pone otro.
 */
fun pausaDeLaFicha(titulo: Titulo, enCurso: EnCurso?, e: EstadoEpisodios): EnCurso? =
    enCurso?.takeUnless { titulo.tipo == Tipo.SERIE && e.carga == CargaEpisodios.LISTO && e.enCurso == null }

/**
 * El episodio que pone «Reproducir» en una serie: el elegido; si no, el que está a medias; si no, el primero sin ver que va detrás
 * del último terminado en este aparato, si es de la temporada abierta; si no, el que va detrás del más avanzado de los vistos en ella, ya
 * emitido, aunque falten otros de antes (como en Android TV); si no, el primero sin ver de ella que haya salido; si no, el último visto, o su
 * primero. Con los especiales abiertos, o una temporada de la que no ha salido nada, el que toca de la temporada en que se estaba
 * ([EstadoEpisodios.deLaSerie]), salvo que haya uno a medias. Null en una
 * película o sin episodios.
 */
fun episodioQueToca(titulo: Titulo, e: EstadoEpisodios, ahora: Instant = Instant.now()): EpisodioTele? {
    if (titulo.tipo != Tipo.SERIE) return null
    e.elegido?.let { return it }
    e.enCurso?.let { (t, n) -> (e.episodios + e.deLaSerie).firstOrNull { it.temporada == t && it.numero == n }?.let { return it } }
    val episodios = e.deLaSerie.ifEmpty { e.episodios }
    val haSalido = { it: EpisodioTele -> it.emision?.isAfter(ahora) != true }
    val sinVer = { it: EpisodioTele -> (it.temporada to it.numero) !in e.vistos && haSalido(it) }
    val terminado = episodios.indexOfFirst { it.temporada to it.numero == e.ultimoTerminado }
    if (terminado >= 0) episodios.drop(terminado + 1).firstOrNull(sinVer)?.let { return it }
    val visto = episodios.indexOfLast { it.temporada to it.numero in e.vistos }
    if (visto >= 0) episodios.drop(visto + 1).firstOrNull(haSalido)?.let { return it }
    return episodios.firstOrNull(sinVer) ?: episodios.getOrNull(visto)?.takeIf { e.anunciado != null || !haSalido(episodios.last()) } ?: episodios.firstOrNull()
}

/**
 * Bajo «Reproducir»: el episodio que pondrá, o por qué no se puede. Con [sinEpisodios] (Cinemeta no los ha dado), se
 * manda a «Reintentar» de Episodios. Mientras llegan, nada: va el hueco de [cargandoEpisodioReproducir]. [elegido]: pondrá
 * el enlace que la persona eligió la otra vez, y eso va en el sitio del nombre del episodio.
 */
fun textoBotonReproducir(titulo: Titulo, episodio: EpisodioTele?, puede: Boolean, sinEpisodios: Boolean = false, elegido: Boolean = false): String? = when {
    titulo.ids.imdb == null -> Frases.ficha.faltaImdb
    titulo.tipo == Tipo.SERIE && episodio == null && sinEpisodios -> Frases.ficha.sinListaDeEpisodios
    titulo.tipo == Tipo.SERIE && episodio == null -> null
    !puede -> null
    elegido -> listOfNotNull(episodio?.etiqueta, Frases.ficha.conElEnlaceElegido).joinToString(" · ")
    episodio != null -> episodio.etiqueta + (episodio.nombre?.let { " · $it" } ?: "")
    else -> null
}

/** Bajo el botón, «T2 · E5 · Se estrena el 6 nov» si se ha elegido, o se ha abierto la ficha en, un episodio que aún no ha salido. */
fun avisoDeEstreno(e: EstadoEpisodios, ahora: Instant = Instant.now()): String? = (e.elegido ?: e.anunciado)?.let { episodio ->
    TextoEstreno.de(episodio.emision, ahora, RegionEnUso.actual.zona)?.let { "${episodio.etiqueta} · $it" }
}

/**
 * ¿Bajo «Reproducir» va el hueco de lo que viene (Cristal §9.11, sin «Cargando…»)? En una serie con IMDb mientras
 * llega la lista de episodios.
 */
fun cargandoEpisodioReproducir(titulo: Titulo, episodio: EpisodioTele?, sinEpisodios: Boolean = false): Boolean =
    titulo.ids.imdb != null && titulo.tipo == Tipo.SERIE && episodio == null && !sinEpisodios

/**
 * Bajo el nombre de un episodio, lo que se sepa; [sale], si aún no se ha emitido (lleva el calendario delante). [breve] es lo
 * mismo con la fecha en cifras, para donde no quepa con letras.
 */
data class PieEpisodio(val texto: String, val sale: Boolean, val breve: String = texto)

/** «23 oct 2026 · 24 min»; null si no se sabe nada. Lo de a medias lo dice la barra, como en la tele. */
fun pieEpisodio(episodio: EpisodioTele, hoy: LocalDate): PieEpisodio? {
    val minutos = episodio.duracionMin?.let(Frases.formatos::minutos)
    val texto = listOfNotNull(fechaEpisodio(episodio.emision, hoy), minutos).joinToString(" · ").ifEmpty { return null }
    val breve = listOfNotNull(fechaEpisodio(episodio.emision, hoy, enCifras = true), minutos).joinToString(" · ")
    return PieEpisodio(texto, sale = episodio.emision?.let(::dia)?.isAfter(hoy) == true, breve = breve)
}

/**
 * Cómo se reparte el pie de un episodio en [ancho]. Null si cabe [entero] en un renglón; si no, un renglón por trozo, y para cada
 * uno si va en breve porque con letras no cabe ([trozos] es lo que miden así). El último comparte renglón con el ✓, que ocupa [cola].
 */
internal fun renglonesDelPie(entero: Int, trozos: List<Int>, ancho: Int, cola: Int): List<Boolean>? =
    if (entero + cola <= ancho) null
    else trozos.mapIndexed { i, mide -> mide + (if (i == trozos.lastIndex) cola else 0) > ancho }

/**
 * Si el pie va en un renglón con la fecha en cifras («1/10/18 · 7 min ✓»): solo cuando [entero] cabe en [ancho] y es el ✓ ([cola]) lo
 * que lo parte, para que la fila de un episodio visto no quede más alta. [breve] es lo que mide en cifras.
 */
internal fun pieEnCifras(entero: Int, breve: Int, ancho: Int, cola: Int): Boolean =
    entero <= ancho && entero + cola > ancho && breve + cola <= ancho

/**
 * [texto] («30 oct 2026 · 62 min») para que, si no cabe en un renglón, salte solo por el punto: cada trozo va entero
 * («30 oct 2026 ·» y debajo «62 min»), nunca «min» solo.
 */
fun sinPartirTrozos(texto: String): String = texto.split(" · ").joinToString(" · ") { it.replace(' ', '\u00A0') }

/** El día del estreno aquí, el mismo que dice «Episodios de esta semana». */
private fun dia(emision: Instant): LocalDate = DiaDeEmision.de(emision, RegionEnUso.actual.zona)

/**
 * Fecha de estreno de un episodio: «8 ene 2021», «Hoy» o, sin emitir, «6 nov» (el calendario de delante dice que sale
 * ese día); null si no se sabe. [enCifras], «8/1/21» en vez de «8 ene 2021».
 */
fun fechaEpisodio(emision: Instant?, hoy: LocalDate, enCifras: Boolean = false): String? {
    val fecha = emision?.let(::dia) ?: return null
    return when {
        fecha == hoy -> Frases.formatos.hoy
        fecha.isAfter(hoy) && fecha.year == hoy.year -> Frases.formatos.diaMesDeEstreno(fecha.dayOfMonth, fecha.monthValue)
        enCifras -> Frases.formatos.diaMesAnioEnCifras(fecha.dayOfMonth, fecha.monthValue, fecha.year)
        else -> Frases.formatos.diaMesAnioDeEstreno(fecha.dayOfMonth, fecha.monthValue, fecha.year)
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
    (if (temporada > 0) Frases.ficha.temporadaNumero(temporada) else Frases.ficha.especiales) + (anios[temporada]?.let { " · $it" } ?: "")

/**
 * «Disponible en España en Netflix, HBO Max y Filmin», en el orden de la tele; null si no está en ninguna. El país es el de
 * las plataformas que se piden ahora, que va con el idioma del contenido.
 */
fun disponibleEn(plataformas: List<Plataforma>): String? {
    if (plataformas.isEmpty()) return null
    return Frases.ficha.disponibleEn(RegionEnUso.actual.pais, Frases.formatos.lista(plataformas.map { it.nombre }))
}

/** Si el título está en lo visto de la cuenta (con lo marcado en el móvil que aún no ha subido): lo mismo que la marca de los carteles. */
fun estaVisto(titulo: Titulo, vistos: Set<String>): Boolean = titulo.clave in vistos

/** El botón de la ficha dice lo que ya pasó: «Vista» si lo está. */
fun textoBotonVisto(visto: Boolean): String = Frases.ficha.botonVisto(visto)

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
fun textoBotonApuntar(apuntada: Boolean): String = Frases.ficha.botonApuntar(apuntada)

/** Lo que se dice al tocar Visto o Apuntar sin cuenta (o con la sesión cerrada): el título y la frase de la hoja. */
fun avisoSinCuenta(aviso: AvisoTrakt): Pair<String, String> = when (aviso) {
    AvisoTrakt.SIN_VINCULAR -> Frases.ficha.haceFaltaCuenta to Frases.ficha.haceFaltaCuentaTexto
    AvisoTrakt.CADUCADA -> Frases.ficha.sesionCerrada to Frases.ficha.sesionCerradaTexto
}
