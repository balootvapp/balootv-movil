package app.balootv.movil.dominio

import app.balootv.cerebro.textos.Frases
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.time.Instant

/**
 * Una escritura en Trakt que espera en la cola (`ColaEscrituras`), guardada en Room como JSON. Todas son
 * idempotentes: repetir una ya hecha no cambia nada en Trakt.
 */
@Serializable
sealed interface Operacion {
    val tipo: Tipo
    val tmdbId: Int

    /** La de `Titulo.clave` y `Apuntado.clave`: las operaciones de un mismo título se ordenan y sustituyen por ella. */
    val clave: String get() = "${tipo.name}:${Ids(tmdbId).clave}"

    fun aJson(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** null si el JSON es de una versión que ya no existe. */
        fun desdeJson(texto: String): Operacion? =
            try {
                json.decodeFromString(serializer(), texto)
            } catch (_: SerializationException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
    }
}

/** Apuntar en Mi lista: la lista de seguimiento de Trakt (la misma que la tele). Un solo paso. */
@Serializable
@SerialName("pendiente")
data class AnadirPendiente(override val tipo: Tipo, override val tmdbId: Int) : Operacion

/** Quitar un título de la lista de seguimiento. */
@Serializable
@SerialName("quitar")
data class Quitar(override val tipo: Tipo, override val tmdbId: Int) : Operacion

/**
 * Una película vista, al historial de Trakt. Las series no: apuntaría todos sus episodios. Con [respaldo], es la
 * del reproductor cuando el «stop» de Trakt no tuvo respuesta: antes de subirla se mira si Trakt ya la tiene.
 */
@Serializable
@SerialName("visto")
data class MarcarVisto(
    override val tipo: Tipo,
    override val tmdbId: Int,
    @Serializable(with = InstanteIso::class) val vistoEn: Instant,
    val respaldo: Boolean = false,
) : Operacion {
    init {
        require(tipo == Tipo.PELICULA) { Frases.cuentas.soloPeliculas }
    }
}

/**
 * Quitar un título de «Seguir viendo»: `DELETE sync/playback/{id}` de cada una de sus entradas ([playbackIds]; cada
 * borrada sale de la lista al momento, así que al reanudar no se repite) y, en una serie con [ocultarSerie], además
 * `POST users/hidden/progress_watched`, para que deje de salir en el progreso de Trakt y en la tele ([ocultada]).
 *
 * Con [hasta] (lo pide quien lo quita de «Seguir viendo» a mano), al subir se buscan además en la cuenta las pausas de
 * ese título de hasta ese momento y se borran también: la tarjeta puede venir de lo recién visto en el aparato, con una
 * pausa que la cuenta aún no había dado (o con entradas de antes), y sin esto volvería en el siguiente refresco.
 */
@Serializable
@SerialName("quitar_seguir")
data class QuitarDeSeguirViendo(
    override val tipo: Tipo,
    override val tmdbId: Int,
    val playbackIds: List<Long>,
    val ocultarSerie: Boolean,
    val ocultada: Boolean = false,
    @Serializable(with = InstanteIso::class) val hasta: Instant? = null,
) : Operacion {
    init {
        require(tipo == Tipo.SERIE || !ocultarSerie) { Frases.cuentas.soloSeries }
    }

    /** Si esta operación quita la pausa [playbackId] de la cuenta, pausada en [pausadoEn]. */
    fun cubre(playbackId: Long?, pausadoEn: Instant?): Boolean =
        (playbackId != null && playbackId in playbackIds) ||
            (hasta != null && pausadoEn != null && !pausadoEn.isAfter(hasta.plus(MARGEN_HASTA)))

    companion object {
        /** Lo que puede ir el reloj de la cuenta por delante del del aparato. */
        val MARGEN_HASTA: java.time.Duration = java.time.Duration.ofMinutes(1)
    }
}

/**
 * Un episodio visto (numeración de Trakt), al historial de Trakt. [respaldo], como en [MarcarVisto]. [siFaltaEn]: el IMDb de la
 * serie si se marcó sin saber aún lo visto en la cuenta; antes de subirlo se le pregunta, que apuntarlo otra vez lo contaría dos veces.
 */
@Serializable
@SerialName("visto_episodio")
data class MarcarEpisodioVisto(
    override val tmdbId: Int,
    val temporada: Int,
    val episodio: Int,
    @Serializable(with = InstanteIso::class) val vistoEn: Instant,
    val respaldo: Boolean = false,
    val siFaltaEn: String? = null,
) : Operacion {
    override val tipo: Tipo get() = Tipo.SERIE
}

/** Un episodio con el número que le da la cuenta. */
@Serializable
data class EpisodioEnCuenta(val temporada: Int, val episodio: Int)

/** Varios episodios vistos de golpe (la temporada entera, desde el menú de un episodio), en una sola escritura. */
@Serializable
@SerialName("visto_episodios")
data class MarcarEpisodiosVistos(
    override val tmdbId: Int,
    val episodios: List<EpisodioEnCuenta>,
    @Serializable(with = InstanteIso::class) val vistoEn: Instant,
) : Operacion {
    override val tipo: Tipo get() = Tipo.SERIE
}

/**
 * Quitar de lo visto uno o varios episodios, con todas las veces que se vieron. Los demás de la serie se quedan, así que no la deja
 * sin ver ([vistoEnCola]).
 */
@Serializable
@SerialName("no_visto_episodios")
data class QuitarEpisodiosVistos(override val tmdbId: Int, val episodios: List<EpisodioEnCuenta>) : Operacion {
    override val tipo: Tipo get() = Tipo.SERIE
}

/**
 * Quitar un título del historial de Trakt (`sync/history/remove`): la película, o todos los episodios vistos de la
 * serie. Lo contrario de [MarcarVisto], [MarcarSerieVista] y [MarcarEpisodioVisto].
 */
@Serializable
@SerialName("no_visto")
data class QuitarVisto(override val tipo: Tipo, override val tmdbId: Int) : Operacion

/**
 * Quitar del historial de Trakt una sola vez que se vio algo ([idHistorial], el `id` de `sync/history`), desde la
 * pantalla de Historial. No cambia si el título está visto en la cola ([vistoEnCola]): otras veces pueden
 * quedar. Su clave es la de esa vez, para no frenar ni marcar «sin subir» lo demás del título.
 */
@Serializable
@SerialName("quitar_historial")
data class QuitarDelHistorial(override val tipo: Tipo, override val tmdbId: Int, val idHistorial: Long) : Operacion {
    override val clave: String get() = "historial:$idHistorial"
}

/**
 * De las [operaciones] en cola, en su orden, el último cambio de visto de cada `Titulo.clave`: true si es marcarlo
 * visto, false si es [QuitarVisto]. Trakt aún no lo sabe; el móvil, sí.
 */
fun vistoEnCola(operaciones: List<Operacion>): Map<String, Boolean> = operaciones
    .filter { it is QuitarVisto || it is MarcarVisto || it is MarcarSerieVista || it is MarcarEpisodioVisto || it is MarcarEpisodiosVistos }
    .groupBy { it.clave }
    .mapValues { it.value.last() !is QuitarVisto }

/**
 * Como [vistoEnCola], pero solo lo que deja un título visto entero o sin ver: la película, la serie entera o quitar lo
 * visto. Un episodio suelto no cuenta. Es lo que quita o devuelve un cartel en las filas que no muestran lo visto.
 */
fun vistoEnteroEnCola(operaciones: List<Operacion>): Map<String, Boolean> = operaciones
    .filter { it is QuitarVisto || it is MarcarVisto || it is MarcarSerieVista }
    .groupBy { it.clave }
    .mapValues { it.value.last() !is QuitarVisto }

/** Las claves marcadas como no vistas que aún esperan en la cola: Trakt todavía las da por vistas. */
fun desmarcadas(operaciones: List<Operacion>): Set<String> = vistoEnCola(operaciones).filterValues { !it }.keys

/**
 * Devolver una serie oculta (Ajustes › Series ocultas): sale de las ocultas del progreso y de las abandonadas en Trakt,
 * y vuelve a «Seguir viendo» aquí y en la tele.
 */
@Serializable
@SerialName("devolver_serie")
data class DevolverSerie(override val tmdbId: Int) : Operacion {
    override val tipo: Tipo get() = Tipo.SERIE
}

/**
 * Una serie entera vista: al historial sin temporadas, y Trakt marca todos los episodios emitidos. Se pide
 * explícitamente desde la hoja, así que aquí esa regla no vale.
 */
@Serializable
@SerialName("visto_serie")
data class MarcarSerieVista(
    override val tmdbId: Int,
    @Serializable(with = InstanteIso::class) val vistoEn: Instant,
) : Operacion {
    override val tipo: Tipo get() = Tipo.SERIE
}
