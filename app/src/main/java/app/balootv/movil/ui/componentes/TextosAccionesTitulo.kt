package app.balootv.movil.ui.componentes

import app.balootv.movil.dominio.AccionTitulo

/** El botón de cada acción de la hoja de la pulsación larga. */
fun textoAccion(accion: AccionTitulo): String = when (accion) {
    AccionTitulo.AnadirAMiLista -> "Añadir a Mi lista"
    AccionTitulo.QuitarDeMiLista -> "Quitar de Mi lista"
    AccionTitulo.MarcarVista -> "Marcar como vista"
    AccionTitulo.MarcarNoVista -> "Marcar como no vista"
    AccionTitulo.MarcarSerieNoVista -> "Marcar serie como no vista"
    is AccionTitulo.MarcarEpisodio -> "Marcar episodio ${(accion.enTele ?: accion.episodio).etiqueta} visto"
    AccionTitulo.MarcarSerie -> "Marcar serie entera vista"
    AccionTitulo.QuitarDeSeguirViendo -> "Quitar de Seguir viendo"
}
