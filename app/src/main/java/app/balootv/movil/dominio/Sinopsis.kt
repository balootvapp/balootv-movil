package app.balootv.movil.dominio

/**
 * La sinopsis de TMDB sin la publicidad que le meten algunas fichas (una frase de reclamo, la dirección de una web): se
 * quitan las frases que la llevan, con el criterio de `PublicidadSubtitulos` (`:cerebro`) para las webs. Los párrafos
 * se mantienen. Si no queda nada, null: la ficha no pinta el hueco.
 *
 * Las expresiones van sin «lookbehind» ni llaves sueltas: el motor de Android (ICU) no acepta lo mismo que el del PC, y
 * cada una se ha ejercitado en un aparato (la 0.12.1 se cerraba por una así).
 */
object Sinopsis {

    private val FIN_DE_FRASE = Regex("""([.!?…])\s+""")

    // Sobre el texto tal cual: el final de una web va todo en minúsculas («Ejemplo.biz») o todo en mayúsculas
    // («EJEMPLO.COM»), y así «pueblo.Me llamo» (una errata sin espacio) no se toma por «pueblo.me».
    private val WEB = Regex(
        """(?i:\bwww\.|https?://)""" +
            """|\b[A-Za-z0-9-]{2,}\.(?:com|net|org|wtf|to|tv|info|cc|ws|biz|me|io|xyz|club|site|nu|li|lol|mx|ar)\b""" +
            """|\b[A-Z0-9-]{2,}\.(?:COM|NET|ORG|WTF|TO|TV|INFO|CC|WS|BIZ|ME|IO|XYZ|CLUB|SITE|NU|LI|LOL|MX|AR)\b""",
    )
    private val ANUNCIO = Regex(
        """\b(?:ver|mirar|descargar|desc[aá]rgala|disfruta(?:r)?(?: de)?)\s+(?:la\s+película\s+|la\s+serie\s+|aquí\s+)?""" +
            """(?:gratis|online|completa|en\s+hd|en\s+línea)\b""" +
            """|\bpel[ií]cula\s+completa\s+(?:online|gratis|en\s+hd|hd|en\s+español|en\s+castellano)\b""" +
            """|\bonline\s+gratis\b|\bgratis\s+(?:online|en\s+hd|en\s+español)\b""" +
            """|\b(?:castellano|español)\s+latino\s+(?:hd|online|gratis)\b""",
    )

    /** Por párrafos (se mantienen) y, dentro de cada uno, por frases. */
    fun limpia(texto: String?): String? {
        val t = texto?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return t.lines().mapNotNull(::parrafo).joinToString("\n").takeIf { it.isNotBlank() }
    }

    private fun parrafo(texto: String): String? =
        FIN_DE_FRASE.replace(texto.trim(), "$1\n").split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() && !esAnuncio(it) }
            .joinToString(" ")
            .takeIf { it.isNotBlank() }

    private fun esAnuncio(frase: String): Boolean = WEB.containsMatchIn(frase) || ANUNCIO.containsMatchIn(frase.lowercase())
}
