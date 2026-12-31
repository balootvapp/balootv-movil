package app.balootv.movil.ui.componentes

import app.balootv.cerebro.textos.Frases
import app.balootv.movil.dominio.AccionTitulo
import app.balootv.movil.dominio.Episodio

/** El botón de cada acción de la hoja de la pulsación larga. */
fun textoAccion(accion: AccionTitulo): String = when (accion) {
    AccionTitulo.AnadirAMiLista -> Frases.acciones.anadirAMiLista
    AccionTitulo.QuitarDeMiLista -> Frases.acciones.quitarDeMiLista
    AccionTitulo.MarcarVista -> Frases.acciones.marcarComoVista
    AccionTitulo.MarcarNoVista -> Frases.acciones.marcarComoNoVista
    AccionTitulo.MarcarSerieNoVista -> Frases.acciones.marcarSerieNoVista
    is AccionTitulo.MarcarEpisodio -> Frases.acciones.marcarEpisodio((accion.enTele ?: accion.episodio).etiqueta)
    is AccionTitulo.MarcarQueToca -> Frases.acciones.marcarEpisodio(Episodio(accion.episodio.temporada, accion.episodio.numero, null, null).etiqueta)
    AccionTitulo.MarcarSerie -> Frases.acciones.marcarSerie
    AccionTitulo.QuitarDeSeguirViendo -> Frases.acciones.quitarDeSeguirViendo
    AccionTitulo.DejarDeSeguir -> Frases.acciones.dejarDeSeguir
    AccionTitulo.VolverASeguir -> Frases.acciones.volverASeguir
}

/** Lo que se dice al dejar de seguir la serie [nombre] o al volver a seguirla; [bien], si se ha podido guardar. */
fun avisoSeguir(nombre: String, seguir: Boolean, bien: Boolean): String = when {
    !bien -> Frases.acciones.noSeHaPodidoGuardar
    seguir -> Frases.acciones.laSiguesOtraVez(nombre)
    else -> Frases.acciones.yaNoLaSigues
}
