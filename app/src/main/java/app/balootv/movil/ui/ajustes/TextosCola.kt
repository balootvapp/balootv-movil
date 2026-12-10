package app.balootv.movil.ui.ajustes

import app.balootv.movil.dominio.AnadirPendiente
import app.balootv.movil.dominio.DevolverSerie
import app.balootv.movil.dominio.MarcarEpisodioVisto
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
        val de = nombre ?: if (operacion.tipo == Tipo.SERIE) "la serie ${operacion.tmdbId}" else "la película ${operacion.tmdbId}"
        val accion = when (operacion) {
            is AnadirPendiente -> "Apuntar"
            is Quitar -> "Quitar de Mi lista"
            is MarcarVisto -> "Marcar visto"
            is MarcarEpisodioVisto -> "Marcar visto T${operacion.temporada} · E${operacion.episodio}"
            is MarcarSerieVista -> "Marcar vista entera"
            is QuitarVisto -> "Marcar como no visto"
            is QuitarDelHistorial -> "Quitar una vez del historial"
            is QuitarDeSeguirViendo -> "Quitar de Seguir viendo"
            is DevolverSerie -> "Devolver a Seguir viendo"
        }
        return "$accion: $de"
    }
}
