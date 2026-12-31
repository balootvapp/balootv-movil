package app.balootv.movil.ui.ajustes

import app.balootv.cerebro.ajustes.CreditosBalooTV
import app.balootv.cerebro.textos.Frases

/**
 * Lo que dice «Acerca de» (Cristal §13, app pública): sin sello; la licencia, el enlace al código y los créditos. La
 * licencia y los créditos son los mismos que en Windows ([CreditosBalooTV]).
 */
object TextosAcercaDe {
    val DESCRIPCION: String get() = Frases.ajustes.descripcionMovil

    val LICENCIA: String get() = CreditosBalooTV.LICENCIA

    /** El repositorio público de esta app. */
    const val CODIGO = "https://github.com/balootvapp/balootv-movil"

    val CREDITOS: List<String> get() = CreditosBalooTV.CREDITOS
}
