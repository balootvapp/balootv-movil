package app.balootv.movil.ui.ajustes

import androidx.annotation.DrawableRes
import app.balootv.cerebro.ajustes.SeccionAjustes
import app.balootv.movil.ui.componentes.Iconos
import app.balootv.movil.ui.tema.Apariencia

/**
 * Cada pantalla de Ajustes: las siete de la lista principal ([SeccionAjustes], mismo orden y nombres que la tele y
 * Windows) y las que se abren desde dentro de ellas ([padre]).
 */
enum class PaginaAjustes(val titulo: String, val padre: PaginaAjustes? = null) {
    CUENTA(SeccionAjustes.CUENTA.titulo),
    SERVICIOS(SeccionAjustes.SERVICIOS.titulo),
    FUENTES(SeccionAjustes.FUENTES.titulo),
    DESCARGAS(SeccionAjustes.DESCARGAS.titulo),
    CATALOGO(SeccionAjustes.CATALOGO.titulo),
    APARIENCIA(SeccionAjustes.APARIENCIA.titulo),
    ACERCA_DE(SeccionAjustes.ACERCA_DE.titulo),
    QUITADAS("Quitadas de Seguir viendo", CUENTA),
    SIN_SUBIR("Sin subir", CUENTA),
    CREDITOS("Créditos y licencias", ACERCA_DE),
    ;

    /** La fila de la lista principal a la que pertenece (ella misma si es una de las siete). */
    val raiz: PaginaAjustes get() = padre?.raiz ?: this

    companion object {
        /** Las de la lista principal del móvil y la tablet, en su orden. */
        val PRINCIPALES: List<PaginaAjustes> = SeccionAjustes.MOVIL.map { valueOf(it.name) }

        /** La de una ruta; una que no exista (de una versión vieja), Cuenta. */
        fun de(nombre: String?): PaginaAjustes = entries.firstOrNull { it.name == nombre } ?: CUENTA

        @DrawableRes
        fun icono(p: PaginaAjustes): Int = when (p.raiz) {
            CUENTA -> Iconos.Cuenta
            SERVICIOS -> Iconos.Servicios
            FUENTES -> Iconos.Fuentes
            DESCARGAS -> Iconos.Descargas
            CATALOGO -> Iconos.CatalogoAjustes
            APARIENCIA -> Iconos.Apariencia
            else -> Iconos.Info
        }
    }
}

/** El nombre de cada apariencia en Ajustes. */
fun nombreApariencia(a: Apariencia): String = when (a) {
    Apariencia.OSCURO -> "Oscuro"
    Apariencia.CLARO -> "Claro"
    Apariencia.SISTEMA -> "Como el sistema"
}
