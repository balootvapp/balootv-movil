package app.balootv.movil.ui.inicio

import app.balootv.cerebro.textos.Frases
import app.balootv.movil.dominio.ClaseFila

/** Los títulos de las filas de recomendaciones del Inicio, puros para probarlos en JVM. */

fun tituloFila(clase: ClaseFila): String = when (clase) {
    is ClaseFila.TemporadaNueva -> Frases.inicio.temporadaNueva
    ClaseFila.ParaTi -> Frases.carteles.paraTi
    is ClaseFila.PorqueViste -> Frases.inicio.porqueViste(clase.titulo.titulo)
    ClaseFila.EstaSemana -> Frases.inicio.estaSemana
    ClaseFila.EsteMes -> Frases.inicio.masVistoMes
    is ClaseFila.DeTemporada -> clase.nombre
}

/** Bajo el cartel de la fila de temporada nueva: «Temporada 3». */
fun pieTemporada(temporada: Int): String = Frases.ficha.temporadaNumero(temporada)
