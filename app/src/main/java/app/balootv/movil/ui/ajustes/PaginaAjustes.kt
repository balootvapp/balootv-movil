package app.balootv.movil.ui.ajustes

import androidx.annotation.DrawableRes
import app.balootv.cerebro.ajustes.SeccionAjustes
import app.balootv.movil.ui.componentes.Iconos

/**
 * Cada pantalla de Ajustes: las siete de la lista principal ([SeccionAjustes], mismo orden y nombres que la tele y
 * Windows) y las que se abren desde dentro de ellas ([padre]).
 */
enum class PaginaAjustes(val titulo: String, val padre: PaginaAjustes? = null) {
    CUENTA(SeccionAjustes.CUENTA.titulo),
    SERVICIOS(SeccionAjustes.SERVICIOS.titulo),
    FUENTES(SeccionAjustes.FUENTES.titulo),
    DESCARGAS(SeccionAjustes.DESCARGAS.titulo),
    ALMACENAMIENTO(SeccionAjustes.ALMACENAMIENTO.titulo),
    CATALOGO(SeccionAjustes.CATALOGO.titulo),
    ACERCA_DE(SeccionAjustes.ACERCA_DE.titulo),
    QUITADAS("Quitadas de Seguir viendo", CUENTA),
    SIN_SUBIR("Sin subir", CUENTA),
    CREDITOS("Créditos y licencias", ACERCA_DE),
    ;

    /** La fila de la lista principal a la que pertenece (ella misma si es una de las siete). */
    val raiz: PaginaAjustes get() = padre?.raiz ?: this

    companion object {
        /** La de una ruta; una que no exista (de una versión vieja), Cuenta. */
        fun de(nombre: String?): PaginaAjustes = entries.firstOrNull { it.name == nombre } ?: CUENTA

        @DrawableRes
        fun icono(p: PaginaAjustes): Int = when (p.raiz) {
            CUENTA -> Iconos.Cuenta
            SERVICIOS -> Iconos.Servicios
            FUENTES -> Iconos.Fuentes
            DESCARGAS -> Iconos.Descargas
            ALMACENAMIENTO -> Iconos.Almacenamiento
            CATALOGO -> Iconos.CatalogoAjustes
            else -> Iconos.Info
        }
    }
}
