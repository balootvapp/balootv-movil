package app.balootv.movil.dominio

import app.balootv.cerebro.textos.Frases
import java.util.Locale

/**
 * C9 (`compartido/generos.json`): los géneros de la línea de datos, igual que en la tele. TMDB deja en inglés los de
 * series («Sci-Fi & Fantasy») y, si le falta la traducción, también los de películas.
 */
object Generos {

    private val TRADUCCIONES = mapOf(
        "action & adventure" to "Acción y aventura",
        "sci-fi & fantasy" to "Ciencia ficción y fantasía",
        "war & politics" to "Bélica y política",
        "kids" to "Infantil",
        "news" to "Noticias",
        "reality" to "Reality",
        "soap" to "Telenovela",
        "talk" to "Entrevistas",
        "action" to "Acción",
        "adventure" to "Aventura",
        "animation" to "Animación",
        "comedy" to "Comedia",
        "crime" to "Crimen",
        "documentary" to "Documental",
        "drama" to "Drama",
        "family" to "Familia",
        "fantasy" to "Fantasía",
        "history" to "Historia",
        "horror" to "Terror",
        "music" to "Música",
        "mystery" to "Misterio",
        "romance" to "Romance",
        "science fiction" to "Ciencia ficción",
        "tv movie" to "Película de TV",
        "thriller" to "Suspense",
        "war" to "Bélica",
        "western" to "Western",
    )

    /** Cuántas hay en la tabla, para comprobar que es la de la tele. */
    val cuantas: Int get() = TRADUCCIONES.size

    /** El nombre en castellano, sin distinguir mayúsculas; lo que no está en la tabla, igual. */
    fun traducir(genero: String): String = TRADUCCIONES[genero.trim().lowercase(Locale.ROOT)] ?: genero

    /**
     * «Ciencia ficción y fantasía, película de TV»: los dos primeros, traducidos; el primero empieza en mayúscula y el
     * segundo en minúscula, cambiando solo la primera letra para que las siglas se queden. Null sin ninguno.
     */
    fun linea(generos: List<String>): String? = generos.take(2).takeIf { it.isNotEmpty() }
        ?.mapIndexed { i, genero ->
            val traducido = Frases.generos.de(traducir(genero).trim())
            if (i == 0) traducido.replaceFirstChar { it.titlecase(Frases.formatos.local) } else traducido.replaceFirstChar { it.lowercase(Frases.formatos.local) }
        }
        ?.joinToString(", ")
}
