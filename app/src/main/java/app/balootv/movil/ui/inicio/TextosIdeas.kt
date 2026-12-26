package app.balootv.movil.ui.inicio

import app.balootv.movil.dominio.ClaseFila

/** Los títulos de las filas de recomendaciones del Inicio, puros para probarlos en JVM. */

fun tituloFila(clase: ClaseFila): String = when (clase) {
    is ClaseFila.TemporadaNueva -> "Temporada nueva disponible"
    ClaseFila.ParaTi -> "Para ti"
    is ClaseFila.PorqueViste -> "Porque viste «${clase.titulo.titulo}»"
    ClaseFila.EstaSemana -> "Lo que se está viendo esta semana"
    ClaseFila.EsteMes -> "Lo más visto del mes"
    is ClaseFila.DeTemporada -> clase.nombre
}

/** Bajo el cartel de la fila de temporada nueva: «Temporada 3». */
fun pieTemporada(temporada: Int): String = "Temporada $temporada"
