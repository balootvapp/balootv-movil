package app.balootv.movil.dominio

import app.balootv.cerebro.textos.Frases
import java.time.Instant

/**
 * Un episodio en la numeración de la tele (Cinemeta): lo que enseña la ficha para elegir y lo que va en el enlace.
 * [nombre] y [duracionMin], de TMDB en castellano cuando casan por número; si no, el nombre de Cinemeta.
 * [imagen]: la escena del episodio, si Cinemeta la da.
 */
data class EpisodioTele(
    val temporada: Int,
    val numero: Int,
    val nombre: String?,
    val duracionMin: Int? = null,
    val emision: Instant? = null,
    val imagen: String? = null,
) {
    val etiqueta: String get() = etiquetaEpisodio(temporada, numero)
}

/** «T2 · E7», como la tele. */
fun etiquetaEpisodio(temporada: Int, numero: Int): String = Frases.formatos.codigoEpisodio(temporada, numero)
