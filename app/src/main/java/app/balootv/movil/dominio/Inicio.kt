package app.balootv.movil.dominio

import app.balootv.cerebro.inicio.PausaSuperada
import app.balootv.cerebro.reproduccion.Avance
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * Un episodio en la numeración de Trakt (la de las escrituras) y, si Trakt la da, su duración. La etiqueta, «T2 · E4»,
 * como la tele; donde la tele lo numera distinto, Seguir viendo enseña el suyo (`RepositorioEpisodios.enLaTele`).
 */
@Serializable
data class Episodio(val temporada: Int, val numero: Int, val nombre: String?, val duracionMin: Int?) {
    val etiqueta: String get() = etiquetaEpisodio(temporada, numero)
}

/**
 * Algo a medias en Trakt (`sync/playback`). `progreso` va de 0 a 1 (Trakt lo da en tanto por ciento). [playbackId] es
 * la entrada de lo que se enseña (el episodio más reciente de una serie) y [playbackIds], todas las del título: lo que
 * borra «Quitar de Seguir viendo». Lo guardado antes de la 0.5.0 no los tiene.
 */
@Serializable
data class EnCurso(
    val titulo: Titulo,
    val episodio: Episodio?,
    val progreso: Float,
    @Serializable(with = InstanteIso::class) val pausadoEn: Instant,
    val playbackId: Long? = null,
    val playbackIds: List<Long> = emptyList(),
) {
    /**
     * Los minutos que quedan: de una película, de su duración; de un episodio, solo de la suya. La de la serie es una
     * media y no vale (con SIMKL, que no da la del episodio, uno de 62 min en una serie de 42 decía «Quedan 38 min»
     * recién empezado). Null si no se sabe. Menos de un minuto es 0 aunque al redondear diera 1, como en la tele
     * (`TerminaALas.minutosQueda`).
     */
    fun restanteMin(): Int? {
        val duracion = (if (episodio != null) episodio.duracionMin else titulo.duracionMin) ?: return null
        val queda = duracion * (1 - progreso)
        return if (queda < 1) 0 else queda.roundToInt()
    }

    /**
     * Con lo que dura su episodio según la ficha ([minutos], de TMDB: lo mismo que dice la lista de episodios), que
     * manda sobre lo que diga la cuenta. Sin [minutos] o en una película, igual.
     */
    fun conDuracionDeFicha(minutos: Int?): EnCurso =
        if (minutos == null || minutos <= 0 || episodio == null) this else copy(episodio = episodio.copy(duracionMin = minutos))

    /** Lo que la tele reanuda (`WatchProgress.isInProgress`): del 2 % al 90 %, sin llegar; fuera, empieza desde 0. */
    fun empezado(): Boolean = progreso >= EMPEZADO && progreso * 100f < Avance.SEGUIR_HASTA
}

private const val EMPEZADO = 0.02f

/** Lo último visto (`sync/history`): de una serie, el episodio más reciente. */
@Serializable
data class Visto(val titulo: Titulo, val episodio: Episodio?, @Serializable(with = InstanteIso::class) val vistoEn: Instant)

/**
 * Una lista propia de Trakt (las que el usuario creó, `users/me/lists`), con sus películas y series en el orden de
 * Trakt. Solo se leen: la app no crea, cambia ni borra listas.
 */
@Serializable
data class ListaPersonal(val id: Long, val nombre: String, val titulos: List<Titulo>)

/** Un título de la lista de seguimiento de Trakt. */
@Serializable
data class Pendiente(val titulo: Titulo, @Serializable(with = InstanteIso::class) val anadidoEn: Instant)

/** Un episodio que se emite en los próximos siete días (`calendars/my/shows`). */
@Serializable
data class EpisodioSemana(
    val titulo: Titulo,
    val episodio: Episodio,
    @Serializable(with = InstanteIso::class) val emision: Instant,
    /** [episodio] como lo numera la tele, si se sabe y es otro; lo que se enseña. Las escrituras van con [episodio]. */
    val enTele: Episodio? = null,
    /** false si solo se sabe el día (viene de TMDB y no del calendario de Trakt). */
    val conHora: Boolean = true,
) {
    /** Lo que se lee en pantalla: el de la tele si se sabe; si no, el de Trakt. */
    val ensenado: Episodio get() = enTele ?: episodio

    /**
     * Con el día que dice la ficha de la serie, si se sabe ([dia]). Si es otro que el del calendario de la cuenta, vale el de la
     * ficha, y entonces la hora no se sabe.
     */
    fun conDiaDeFicha(dia: LocalDate?, zona: ZoneId): EpisodioSemana =
        if (dia == null || dia == emision.atZone(zona).toLocalDate()) this else copy(emision = dia.atStartOfDay(zona).toInstant(), conHora = false)

    /** Un episodio de una serie, en la numeración de Trakt. */
    val claveEpisodio: String get() = "${titulo.clave}:${episodio.temporada}x${episodio.numero}"
}

/**
 * Lo que enseña Inicio, tal y como quedó en Room la última vez que se pudo hablar con Trakt. [vistoHasta] es de donde
 * sale el siguiente episodio de cada serie en Seguir viendo (C8).
 */
data class Inicio(
    val enCurso: List<EnCurso>,
    val semana: List<EpisodioSemana>,
    val ultimos: List<Visto>,
    val actualizadoEn: Instant,
    val sinConexion: Boolean,
    val vistoHasta: List<VistoHasta> = emptyList(),
)

/** Si después de esta pausa se ha visto ese episodio o uno posterior, según [visto], de donde sale su siguiente ([PausaSuperada]). */
fun EnCurso.superadaPor(visto: EpisodioVisto): Boolean =
    episodio?.let { PausaSuperada.es(it.temporada to it.numero, pausadoEn, visto.temporada to visto.numero, visto.vistoEn) } == true

/** Las pausas que siguen mandando sobre el siguiente episodio de su serie. */
fun List<EnCurso>.sinSuperadas(vistoHasta: List<VistoHasta>): List<EnCurso> {
    val porSerie = vistoHasta.associate { it.titulo.clave to it.episodio }
    return filterNot { e -> porSerie[e.titulo.clave]?.let(e::superadaPor) == true }
}

/** Cuándo se guardó algo de Trakt por última vez y si el último intento de refrescarlo se quedó sin red. */
data class Guardado(val actualizadoEn: Instant, val sinConexion: Boolean)

/** `Instant` como texto ISO 8601 en UTC, igual que las fechas de Trakt. */
object InstanteIso : KSerializer<Instant> {
    override val descriptor = PrimitiveSerialDescriptor("Instante", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: Instant) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): Instant = Instant.parse(decoder.decodeString())
}

/** `LocalDate` como texto ISO (`2026-10-31`), igual que las fechas de TMDB. */
object FechaIso : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("Fecha", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}
