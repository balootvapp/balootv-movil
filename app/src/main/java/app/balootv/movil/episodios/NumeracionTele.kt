package app.balootv.movil.episodios

import app.balootv.movil.trakt.dto.TraktSeasonDto

/** Un episodio en una numeración (la de Trakt o la de la tele), con su título para emparejar. */
data class EntradaEpisodio(val temporada: Int, val numero: Int, val nombre: String?)

/**
 * De la numeración de Trakt a la de la tele, como hace ella (`TraktEpisodeMapping.kt` de la app de Android TV, al revés): con
 * las mismas temporadas, el mismo número; si no, el único de la tele con el mismo título y, si no, el que ocupa la misma
 * posición contando desde el primero. Sin los especiales (temporada 0) en ninguna de las dos.
 */
object NumeracionTele {

    fun deTrakt(
        temporada: Int,
        numero: Int,
        nombre: String?,
        trakt: List<EntradaEpisodio>,
        tele: List<EntradaEpisodio>,
    ): EntradaEpisodio? {
        val enTele = tele.filter { it.temporada > 0 }.sortedWith(compareBy(EntradaEpisodio::temporada, EntradaEpisodio::numero))
        val enTrakt = trakt.filter { it.temporada > 0 }.sortedWith(compareBy(EntradaEpisodio::temporada, EntradaEpisodio::numero))
        if (enTele.isEmpty()) return null
        if (enTrakt.isNotEmpty() && porTemporada(enTrakt) == porTemporada(enTele)) {
            return enTele.firstOrNull { it.temporada == temporada && it.numero == numero }
        }
        val origen = enTrakt.firstOrNull { it.temporada == temporada && it.numero == numero }
        val titulo = normalizar(nombre ?: origen?.nombre)
        if (util(titulo)) {
            enTele.filter { normalizar(it.nombre) == titulo }.singleOrNull()?.let { return it }
        }
        val posicion = origen?.let(enTrakt::indexOf) ?: return null
        return enTele.getOrNull(posicion)
    }

    /**
     * De la numeración de la tele ([tele], todos sus episodios) a otra de la que solo se sabe cuántos episodios tiene
     * cada temporada ([otra], la de TMDB): con las mismas temporadas, el mismo número; si no, por la posición contando
     * desde el primero (DAN DA DAN: el T2 · E7 de la tele, 19.º, es el T1 · E19 de TMDB). Null si la otra tiene menos.
     */
    fun aOtra(temporada: Int, numero: Int, tele: List<EntradaEpisodio>, otra: Map<Int, Int>): Pair<Int, Int>? {
        val enTele = tele.filter { it.temporada > 0 }.sortedWith(compareBy(EntradaEpisodio::temporada, EntradaEpisodio::numero))
        val temporadas = otra.filter { (t, n) -> t > 0 && n > 0 }.toSortedMap()
        if (porTemporada(enTele) == temporadas) return if (numero <= (temporadas[temporada] ?: 0)) temporada to numero else null
        var resto = enTele.indexOfFirst { it.temporada == temporada && it.numero == numero }.takeIf { it >= 0 } ?: return null
        for ((t, cuantos) in temporadas) {
            if (resto < cuantos) return t to resto + 1
            resto -= cuantos
        }
        return null
    }

    private fun porTemporada(episodios: List<EntradaEpisodio>) = episodios.groupingBy { it.temporada }.eachCount()

    private fun normalizar(titulo: String?): String =
        titulo.orEmpty().lowercase().replace(NO_ALFANUMERICO, " ").trim().replace(ESPACIOS, " ")

    /** «Episode 3» no dice nada: con esos títulos se va por la posición. */
    private fun util(titulo: String) = titulo.isNotBlank() && !GENERICO.matches(titulo)

    private val NO_ALFANUMERICO = Regex("[^a-z0-9]+")
    private val ESPACIOS = Regex("\\s+")
    private val GENERICO = Regex("(episode|ep|e) \\d+")
}

/** Las temporadas de Trakt (`shows/{id}/seasons?extended=episodes`) como entradas, sin especiales. */
fun List<TraktSeasonDto>.aEntradas(): List<EntradaEpisodio> =
    filter { (it.number ?: 0) > 0 }.flatMap { temporada ->
        temporada.episodes.orEmpty().mapNotNull { episodio ->
            val t = episodio.season ?: temporada.number ?: return@mapNotNull null
            EntradaEpisodio(t, episodio.number ?: return@mapNotNull null, episodio.title)
        }
    }
