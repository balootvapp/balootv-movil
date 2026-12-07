package app.balootv.movil.dominio

import kotlinx.serialization.Serializable
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Un episodio visto (numeración de Trakt), la última vez que se vio y su título en el historial, que es el que la tele
 * casa con su lista para numerarlo.
 */
@Serializable
data class EpisodioVisto(
    val temporada: Int,
    val numero: Int,
    @Serializable(with = InstanteIso::class) val vistoEn: Instant,
    val nombre: String? = null,
)

/** De una serie, lo más avanzado de lo visto en los últimos 60 días: de ahí sale su siguiente episodio (C8). */
@Serializable
data class VistoHasta(val titulo: Titulo, val episodio: EpisodioVisto)

/**
 * C8 (`compartido/siguiente.json`): el siguiente episodio de Seguir viendo, igual que en la tele
 * (`resolveNextUpVideoFromMeta`, con sus ajustes por defecto: desde lo más avanzado y con lo no emitido).
 */
object SiguienteEpisodio {

    /** Lo visto antes no cuenta (`DEFAULT_CONTINUE_WATCHING_DAYS_CAP` de la tele). */
    val VENTANA: Duration = Duration.ofDays(60)

    /** Una temporada nueva sale si se estrena en estos días o menos (`CW_NEXT_UP_NEW_SEASON_UNAIRED_WINDOW_DAYS`). */
    private const val DIAS_ESTRENO = 7L

    private val MADRID: ZoneId = ZoneId.of("Europe/Madrid")

    /** De lo visto en la [VENTANA], lo más avanzado sin la temporada 0; a igualdad, la vez más reciente. */
    fun semilla(vistos: List<EpisodioVisto>, ahora: Instant): EpisodioVisto? {
        val desde = ahora.minus(VENTANA)
        return vistos.filter { it.temporada > 0 && !it.vistoEn.isBefore(desde) }
            .maxWithOrNull(compareBy<EpisodioVisto>({ it.temporada }, { it.numero }, { it.vistoEn }))
    }

    /**
     * El que va después de [temporada]·[numero] en [episodios] (numeración de la tele). De la misma temporada, sale
     * aunque no se haya emitido; de otra, solo con fecha y si se emite en [DIAS_ESTRENO] días o menos.
     */
    fun despues(temporada: Int, numero: Int, episodios: List<EpisodioTele>, hoy: LocalDate): EpisodioTele? {
        val lista = episodios.filter { it.temporada > 0 }.sortedWith(compareBy({ it.temporada }, { it.numero }))
        val visto = lista.indexOfFirst { it.temporada == temporada && it.numero == numero }
        if (visto < 0) return null
        return lista.drop(visto + 1).firstOrNull { episodio ->
            if (episodio.temporada == temporada) return@firstOrNull true
            val fecha = episodio.emision?.atZone(MADRID)?.toLocalDate() ?: return@firstOrNull false
            !fecha.isAfter(hoy.plusDays(DIAS_ESTRENO))
        }
    }

    /** Para ordenar la fila: el estreno si salió después de verlo y hace menos de la [VENTANA]; si no, cuándo se vio. */
    fun orden(vistoEn: Instant, siguiente: EpisodioTele, ahora: Instant): Instant {
        val estreno = siguiente.emision ?: return vistoEn
        val nuevo = !estreno.isAfter(ahora) && estreno.isAfter(vistoEn) && estreno.isAfter(ahora.minus(VENTANA))
        return if (nuevo) estreno else vistoEn
    }
}
