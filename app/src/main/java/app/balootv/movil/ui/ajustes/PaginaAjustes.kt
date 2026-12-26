package app.balootv.movil.ui.ajustes

import androidx.annotation.DrawableRes
import app.balootv.cerebro.ajustes.ConfiguracionAvanzada
import app.balootv.cerebro.ajustes.SeccionAjustes
import app.balootv.cerebro.catalogo.TextosFilas
import app.balootv.cerebro.carteles.TextosCarteles
import app.balootv.movil.ui.componentes.Iconos

/**
 * Cada pantalla de Ajustes: las ocho de la lista principal ([SeccionAjustes], mismo orden y nombres que la tele y
 * Windows) y las que se abren desde dentro de ellas ([padre]).
 */
enum class PaginaAjustes(val titulo: String, val padre: PaginaAjustes? = null) {
    CUENTA(SeccionAjustes.CUENTA.titulo),
    SERVICIOS(SeccionAjustes.SERVICIOS.titulo),
    FUENTES(SeccionAjustes.FUENTES.titulo),
    DESCARGAS(SeccionAjustes.DESCARGAS.titulo),
    ALMACENAMIENTO(SeccionAjustes.ALMACENAMIENTO.titulo),
    CATALOGO(SeccionAjustes.CATALOGO.titulo),
    CONFIGURACION_AVANZADA(SeccionAjustes.CONFIGURACION_AVANZADA.titulo),
    ACERCA_DE(SeccionAjustes.ACERCA_DE.titulo),
    QUITADAS("Quitadas de Seguir viendo", CUENTA),
    SIN_SUBIR("Sin subir", CUENTA),
    CREDITOS("Créditos y licencias", ACERCA_DE),
    FUENTES_SUBTITULOS(ConfiguracionAvanzada.FUENTES_SUBTITULOS, CONFIGURACION_AVANZADA),
    FILAS_PELICULAS(TextosFilas.PELICULAS, CATALOGO),
    FILAS_SERIES(TextosFilas.SERIES, CATALOGO),
    CARTELES(TextosCarteles.TITULO, CATALOGO),
    CARTELES_DISENOS(TextosCarteles.N_DISENOS, CARTELES),
    CARTELES_RETOCAR(TextosCarteles.N_RETOCAR, CARTELES),
    CARTELES_NOTAS(TextosCarteles.N_NOTAS, CARTELES),
    CARTELES_MDBLIST(TextosCarteles.N_MDBLIST, CARTELES_NOTAS),
    CARTELES_ETIQUETAS(TextosCarteles.N_ETIQUETAS, CARTELES),
    ;

    /** Si es «Carteles» o una de sus páginas: llevan la vista previa al lado. */
    val deCarteles: Boolean get() = this == CARTELES || padre?.deCarteles == true

    /** La fila de la lista principal a la que pertenece (ella misma si es una de las ocho). */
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
            CONFIGURACION_AVANZADA -> Iconos.Avanzada
            else -> Iconos.Info
        }
    }
}
