package app.balootv.movil.ui.inicio

import app.balootv.movil.dominio.ClaseFila
import app.balootv.movil.dominio.EnCurso
import app.balootv.movil.dominio.Episodio
import app.balootv.movil.dominio.EpisodioSemana
import app.balootv.movil.dominio.FilaIdeas
import app.balootv.movil.dominio.Ids
import app.balootv.movil.dominio.Inicio
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.dominio.Visto
import java.time.Duration
import java.time.Instant

/**
 * Un Inicio de muestra para revisar la pantalla sin Trakt (los emuladores no tienen cuenta): `--es balootv.estado
 * demo`, que solo atiende la debug (`EstadoForzado`). Todo inventado, sin carteles, como en las vistas previas.
 */
internal object DemoInicio {
    private val serie = Titulo(Tipo.SERIE, Ids(900_901), "Serie de muestra", anio = 2025)
    private val pelicula = Titulo(Tipo.PELICULA, Ids(900_902), "Película de muestra", anio = 1999, duracionMin = 136)

    /** [n] títulos de muestra alternando los dos, con ids distintos para que cada cartel sea otro. */
    private fun varios(n: Int, desde: Int): List<Titulo> = (0 until n).map { i ->
        val base = if (i % 2 == 0) pelicula else serie
        if (i < 2) base else base.copy(ids = Ids(desde + i), titulo = "${base.titulo} ${i / 2 + 1}")
    }

    val inicio: Inicio
        get() {
            val ahora = Instant.now()
            return Inicio(
                enCurso = listOf(
                    EnCurso(serie, Episodio(1, 3, null, 60), 0.4f, ahora.minus(Duration.ofHours(3))),
                    EnCurso(pelicula, null, 0.57f, ahora.minus(Duration.ofDays(1))),
                ),
                semana = listOf(EpisodioSemana(serie, Episodio(1, 4, null, null), ahora.plus(Duration.ofDays(2)))),
                ultimos = listOf(Visto(pelicula, null, ahora.minus(Duration.ofDays(2)))),
                actualizadoEn = ahora,
                sinConexion = false,
            )
        }

    val ideas: List<FilaIdeas> = listOf(
        FilaIdeas(ClaseFila.ParaTi, varios(8, 900_000)),
        FilaIdeas(ClaseFila.PorqueViste(pelicula), varios(6, 910_000)),
        FilaIdeas(ClaseFila.EstaSemana, varios(6, 920_000)),
    )

    /** Uno de cada tres carteles de las ideas, como si estuviera en Mi lista: para ver la marca sin cuenta. */
    val enTuLista: Set<String> = ideas.flatMap { it.titulos }.filterIndexed { i, _ -> i % 3 == 1 }.mapTo(HashSet()) { it.clave }

    /** Uno de cada cuatro, como si estuviera visto: la marca de «visto» sin cuenta; alguno coincide con Mi lista. */
    val vistos: Set<String> = ideas.flatMap { it.titulos }.filterIndexed { i, _ -> i % 4 == 0 }.mapTo(HashSet()) { it.clave }
}
