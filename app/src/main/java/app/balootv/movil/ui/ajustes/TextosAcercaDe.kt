package app.balootv.movil.ui.ajustes

/**
 * Lo que dice «Acerca de» (Cristal §13, app pública): sin sello; la licencia, el enlace al código y los créditos. Las
 * frases de TMDB y Trakt son las literales de la web (`docs/enfoque.md` de la carpeta BalooTV); no se retocan.
 */
object TextosAcercaDe {
    const val DESCRIPCION = "BalooTV en el móvil y la tablet."

    /** La misma que la tele (`about_gpl_attribution`). */
    const val LICENCIA = "BalooTV se basa en NuvioTV (GPL-3.0)."

    /** El repositorio público de esta app. */
    const val CODIGO = "https://github.com/balootvapp/balootv-movil"

    /** TMDB pide su aviso en la app que usa su API; Trakt, el suyo (en inglés, la frase exacta). */
    val CREDITOS = listOf(
        "Este producto usa la API de TMDB, pero no está respaldado ni certificado por TMDB.",
        "BalooTV usa Trakt, pero no está avalada ni certificada por Trakt.",
        "BalooTV uses Trakt but is not endorsed or certified by Trakt.",
    )
}
