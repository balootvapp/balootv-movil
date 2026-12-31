package app.balootv.movil.dominio

import app.balootv.cerebro.textos.Frases
import java.time.LocalTime

/** C4 (`compartido/termina.json`): lo que tarda y a qué hora acaba, igual que en la tele. */
object TerminaALas {

    /** Sin empezar, con [duracionMin]; empezado, con [restanteMin]. Sin ninguno, null. */
    fun texto(duracionMin: Int?, restanteMin: Int?, ahora: LocalTime): String? {
        if (restanteMin != null) {
            if (restanteMin < 1) return queda(0)
            return Frases.formatos.medidaYFin(queda(restanteMin), hora(fin(restanteMin, ahora)))
        }
        val minutos = duracionMin?.takeIf { it > 0 } ?: return null
        return Frases.formatos.medidaYFin(duracion(minutos), hora(fin(minutos, ahora)))
    }

    /** «Quedan 34 min», «Queda 1 min» y, con 0, «Queda menos de un minuto». La tarjeta de Seguir viendo (C7), sola. */
    fun queda(minutos: Int): String = Frases.formatos.queda(minutos)

    /** «45 min», «1 h 5 min», «2 h». */
    fun duracion(minutos: Int): String = Frases.formatos.duracion(minutos)

    /** La hora de fin sin segundos: se quitan los de [ahora], sin redondear. */
    fun fin(minutos: Int, ahora: LocalTime): LocalTime = ahora.withSecond(0).withNano(0).plusMinutes(minutos.toLong())

    /** «23:18», «0:25». */
    fun hora(hora: LocalTime): String = "${hora.hour}:%02d".format(hora.minute)
}
