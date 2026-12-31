package app.balootv.movil.dominio

import app.balootv.cerebro.textos.Frases
import java.time.Instant

/**
 * C7 (`compartido/seguir.json`): la tarjeta de Seguir viendo, igual que en la tele. A medias es lo que la tele reanuda
 * ([EnCurso.empezado]); lo demás de Trakt no sale. El siguiente episodio de cada serie llega aparte (C8).
 */
object SeguirViendo {

    /**
     * «T2 · E7 · Quedan 35 min», «Quedan 1 h 27 min» o, sin duración, lo que se sepa (de una película, nada: «»). Null
     * si no está a medias: un episodio sin empezar solo sale como el siguiente de su serie (C8). Con [enLaTele], el
     * episodio como lo numera la tele.
     */
    fun detalle(enCurso: EnCurso, enLaTele: Episodio? = null): String? {
        if (!enCurso.empezado()) return null
        val episodio = enCurso.episodio?.let { enLaTele ?: it }
        return listOfNotNull(episodio?.etiqueta, enCurso.restanteMin()?.let(TerminaALas::queda)).joinToString(" · ")
    }

    /**
     * Lo que se ve en la tarjeta: lo mismo que [detalle] pero sin «Quedan», que ya lo dice la barra («T2 · E7 · 35 min»);
     * [detalle] queda para TalkBack. Null si no está a medias.
     */
    fun corto(enCurso: EnCurso, enLaTele: Episodio? = null): String? {
        if (!enCurso.empezado()) return null
        val episodio = enCurso.episodio?.let { enLaTele ?: it }
        val queda = enCurso.restanteMin()?.let { if (it < 1) Frases.formatos.menosDeUnMinuto else TerminaALas.duracion(it) }
        return listOfNotNull(episodio?.etiqueta, queda).joinToString(" · ")
    }

    /** «T4 · E3 · Siguiente episodio», lo que lee TalkBack; en pantalla va el icono de siguiente y la etiqueta. */
    fun siguiente(etiqueta: String): String = Frases.inicio.siguienteEpisodio(etiqueta)

    /** Lo de Trakt que sale en la fila: lo que la tele reanuda. */
    fun sale(enCurso: EnCurso): Boolean = enCurso.empezado()

    /**
     * La fila, como `mergeContinueWatchingItems` de la tele: lo que está a medias y el siguiente de cada serie que no
     * tenga nada a medias, una tarjeta por título y lo más reciente primero.
     */
    fun fila(enCurso: List<EnCurso>, siguientes: List<TarjetaSeguir.Siguiente>): List<TarjetaSeguir> {
        val aMedias = enCurso.filter(::sale).map(TarjetaSeguir::AMedias)
        val conAlgo = aMedias.mapTo(mutableSetOf()) { it.titulo.clave }
        return (aMedias + siguientes.filter { it.titulo.clave !in conAlgo })
            .distinctBy { it.titulo.clave }
            .sortedByDescending { it.orden }
    }
}

/** Una tarjeta de Seguir viendo: algo a medias (C7) o el siguiente episodio de una serie (C8). */
sealed interface TarjetaSeguir {
    val titulo: Titulo

    /** Para ordenar la fila, lo más reciente primero. */
    val orden: Instant

    data class AMedias(val enCurso: EnCurso) : TarjetaSeguir {
        override val titulo: Titulo get() = enCurso.titulo
        override val orden: Instant get() = enCurso.pausadoEn
    }

    data class Siguiente(override val titulo: Titulo, val episodio: EpisodioTele, override val orden: Instant) : TarjetaSeguir
}
