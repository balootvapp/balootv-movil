package app.balootv.movil.dominio

import app.balootv.cerebro.catalogo.nombreDeSaga
import java.time.LocalDate

/** Una parte de una colección de TMDB, con su estreno (null si TMDB no lo trae). */
data class ParteSaga(val titulo: Titulo, val estreno: LocalDate?)

data class PeliculaSaga(val titulo: Titulo, val vista: Boolean)

data class Saga(val nombre: String, val partes: List<PeliculaSaga>)

/** C5 (`compartido/sagas.json`): la fila «La saga» de la ficha de una película, igual que en la tele. */
object Sagas {

    /**
     * Las partes ya estrenadas ([hoy] incluido; sin fecha, fuera), por estreno y, si empatan, por id de TMDB. Con
     * menos de dos, no hay saga. [vistas] son ids de TMDB: lo visto en Trakt más lo marcado que espera subir.
     */
    fun componer(nombre: String?, partes: List<ParteSaga>, vistas: Set<Int>, hoy: LocalDate): Saga? {
        val estrenadas = partes
            .filter { it.estreno?.isAfter(hoy) == false }
            .sortedWith(compareBy({ it.estreno }, { it.titulo.ids.tmdb }))
        if (estrenadas.size < 2) return null
        return Saga(
            nombre = nombreDeSaga(nombre),
            partes = estrenadas.map { PeliculaSaga(it.titulo, it.titulo.ids.tmdb in vistas) },
        )
    }
}
