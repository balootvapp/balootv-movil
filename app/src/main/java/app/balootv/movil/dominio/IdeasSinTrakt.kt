package app.balootv.movil.dominio

import app.balootv.cerebro.inicio.IdeasDeLoVisto
import app.balootv.cerebro.inicio.LoVisto
import app.balootv.cerebro.inicio.TituloVisto
import app.balootv.cerebro.simkl.VistoResumido
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate

/**
 * Un título visto en una cuenta que no es Trakt (hoy, SIMKL): su id de TMDB o, si la cuenta no lo da, el de IMDb; la
 * última vez que se vio, la mayor temporada con algo visto (series) y los episodios vistos en los últimos
 * `SiguienteEpisodio.VENTANA` días cuando se pidió, de donde sale su siguiente episodio. La lógica es la común de
 * `:cerebro` ([LoVisto]); aquí, solo cómo se guarda.
 */
@Serializable
data class VistoCuenta(
    val tipo: Tipo,
    override val tmdb: Int? = null,
    override val imdb: String? = null,
    val nombre: String = "",
    val anio: Int? = null,
    @Serializable(with = InstanteIso::class) val vistoEn: Instant,
    override val ultimaTemporada: Int = 0,
    val recientes: List<EpisodioVisto> = emptyList(),
) : TituloVisto {
    override val serie: Boolean get() = tipo == Tipo.SERIE

    /** El título mínimo, a falta de la ficha de TMDB. */
    fun titulo(): Titulo = Titulo.minimo(tipo, Ids(tmdb, imdb), nombre, anio)

    companion object {
        /** Lo visto de SIMKL ya resumido en `:cerebro`, como se guarda. */
        fun de(v: VistoResumido) = VistoCuenta(
            tipo = if (v.pelicula) Tipo.PELICULA else Tipo.SERIE,
            tmdb = v.tmdb,
            imdb = v.imdb,
            nombre = v.nombre,
            anio = v.anio,
            vistoEn = v.vistoEn,
            ultimaTemporada = v.ultimaTemporada,
            recientes = v.recientes.map { EpisodioVisto(it.temporada, it.numero, it.vistoEn) },
        )
    }
}

/** Lo visto de la cuenta, guardado tras cada cambio en ella. */
@Serializable
data class HistorialCuenta(val vistos: List<VistoCuenta>) {

    /** Lo que, si cambia, obliga a rehacer las ideas ([LoVisto.huella]). */
    val huella: String get() = LoVisto.huella(vistos)
}

/**
 * Las ideas del Inicio sin Trakt, como la tele con SIMKL (`SinCuenta` y `RepositorioInicio.rehacerSinCuenta`).
 * La lógica es la común de `:cerebro` ([IdeasDeLoVisto], la misma que Windows); aquí, con los tipos del
 * móvil.
 */
object IdeasSinTrakt {

    /** Series de las que se busca el siguiente, las más recientes (`CW_MAX_NEXT_UP_LOOKUPS` de la tele). */
    const val MAX_SIGUIENTES = 32

    fun votosRecomendacion(tipo: Tipo): Int = IdeasDeLoVisto.votosRecomendacion(tipo == Tipo.PELICULA)

    /**
     * De cada serie, lo más avanzado de lo visto en la ventana de [ahora] (C8, [LoVisto.enCurso]): de ahí sale su
     * siguiente episodio en «Seguir viendo». La vista más recientemente primero, como mucho [MAX_SIGUIENTES].
     */
    fun vistoHasta(historial: HistorialCuenta, ahora: Instant): List<Pair<VistoCuenta, EpisodioVisto>> =
        LoVisto.enCurso(historial.vistos, ahora, VistoCuenta::recientes).take(MAX_SIGUIENTES)

    /** Los títulos vistos de cuyas recomendaciones sale «Para ti»: los más recientes que no son semilla de hoy. */
    fun fuentesParaTi(vistos: List<VistoFechado>, semillas: List<Titulo>): List<Titulo> =
        IdeasDeLoVisto.fuentesParaTi(vistos, semillas, VistoFechado::titulo, VistoFechado::vistoEn, Titulo::clave)

    /** «Para ti» ([IdeasDeLoVisto.paraTi]), en el orden del día por id de TMDB. */
    fun paraTi(deFuentes: List<List<Titulo>>, deSemillas: List<List<Titulo>>, hoy: LocalDate): List<Titulo> =
        IdeasDeLoVisto.paraTi(deFuentes, deSemillas, Ideas.MAXIMO_POR_FILA, Titulo::clave) { Ideas.ordenDelDia(it, hoy, Ids::tmdb) }
}
