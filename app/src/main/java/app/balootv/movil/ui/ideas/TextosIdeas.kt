package app.balootv.movil.ui.ideas

import app.balootv.movil.dominio.ClaseFila
import app.balootv.movil.dominio.FiltroIdeas

/** Los textos de Ideas, puros para probarlos en JVM. */

fun tituloFila(clase: ClaseFila): String = when (clase) {
    is ClaseFila.TemporadaNueva -> "Ya está aquí la temporada nueva"
    ClaseFila.ParaTi -> "Para ti"
    is ClaseFila.PorqueViste -> "Porque viste «${clase.titulo.titulo}»"
    ClaseFila.EstaSemana -> "Lo que se está viendo esta semana"
    ClaseFila.EsteMes -> "Lo más visto del mes"
}

fun nombreFiltro(filtro: FiltroIdeas): String = when (filtro) {
    FiltroIdeas.Todo -> "Todo"
    FiltroIdeas.Peliculas -> "Películas"
    FiltroIdeas.Series -> "Series"
}

/** Lo que dice Baloo cuando lo guardado no deja ninguna fila con ese filtro. */
fun textoVacio(filtro: FiltroIdeas): String = when (filtro) {
    FiltroIdeas.Todo -> "Hoy no hay ideas nuevas. Mañana habrá más."
    FiltroIdeas.Peliculas -> "Hoy no hay películas nuevas que proponerte. Prueba con Todo."
    FiltroIdeas.Series -> "Hoy no hay series nuevas que proponerte. Prueba con Todo."
}

/** Bajo el cartel de la fila de temporada nueva: «Temporada 3». */
fun pieTemporada(temporada: Int): String = "Temporada $temporada"
