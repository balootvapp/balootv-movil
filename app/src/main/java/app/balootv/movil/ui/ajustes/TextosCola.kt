package app.balootv.movil.ui.ajustes

import app.balootv.cerebro.textos.Frases
import app.balootv.movil.dominio.AnadirPendiente
import app.balootv.movil.dominio.DevolverSerie
import app.balootv.movil.dominio.MarcarEpisodioVisto
import app.balootv.movil.dominio.MarcarEpisodiosVistos
import app.balootv.movil.dominio.QuitarEpisodiosVistos
import app.balootv.movil.dominio.MarcarSerieVista
import app.balootv.movil.dominio.MarcarVisto
import app.balootv.movil.dominio.Operacion
import app.balootv.movil.dominio.Quitar
import app.balootv.movil.dominio.QuitarDeSeguirViendo
import app.balootv.movil.dominio.QuitarDelHistorial
import app.balootv.movil.dominio.QuitarVisto
import app.balootv.movil.dominio.Tipo

/** Los textos de Ajustes › Sin subir a Trakt: qué era cada escritura aparcada, con el [nombre] del título si se sabe. */
object TextosCola {

    /** «Marcar visto T1 · E19: DAN DA DAN»; sin nombre, «…: la serie 123». */
    fun que(operacion: Operacion, nombre: String?): String {
        val de = nombre ?: if (operacion.tipo == Tipo.SERIE) Frases.ajustes.laSerie(operacion.tmdbId) else Frases.ajustes.laPelicula(operacion.tmdbId)
        return with(Frases.ajustes) {
            when (operacion) {
                is AnadirPendiente -> colaApuntar(de)
                is Quitar -> colaQuitar(de)
                is MarcarVisto -> colaVisto(de)
                is MarcarEpisodioVisto -> colaEpisodioVisto(de, operacion.temporada, operacion.episodio)
                is MarcarEpisodiosVistos -> colaEpisodiosVistos(de, operacion.episodios.size)
                is QuitarEpisodiosVistos -> colaEpisodiosNoVistos(de, operacion.episodios.size)
                is MarcarSerieVista -> colaSerieVista(de)
                is QuitarVisto -> colaNoVisto(de)
                is QuitarDelHistorial -> colaUnaVez(de)
                is QuitarDeSeguirViendo -> colaQuitarDeSeguir(de)
                is DevolverSerie -> colaDevolver(de)
            }
        }
    }
}
