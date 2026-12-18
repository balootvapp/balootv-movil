package app.balootv.movil.ui.ajustes

import app.balootv.cerebro.ajustes.CreditosBalooTV

/**
 * Lo que dice «Acerca de» (Cristal §13, app pública): sin sello; la licencia, el enlace al código y los créditos. La
 * licencia y los créditos son los mismos que en Windows ([CreditosBalooTV]).
 */
object TextosAcercaDe {
    const val DESCRIPCION = "BalooTV en el móvil y la tablet."

    const val LICENCIA = CreditosBalooTV.LICENCIA

    /** El repositorio público de esta app. */
    const val CODIGO = "https://github.com/balootvapp/balootv-movil"

    val CREDITOS = CreditosBalooTV.CREDITOS
}
