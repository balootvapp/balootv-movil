package app.balootv.movil.simkl

import app.balootv.cerebro.inicio.LoVisto
import app.balootv.movil.dominio.HistorialCuenta
import app.balootv.movil.dominio.NoSeApunta
import app.balootv.movil.dominio.Servicio
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.trakt.EstadoCuenta
import app.balootv.movil.trakt.RepositorioVistos
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * SIMKL guarda un solo estado por título: lo ya visto o empezado no se puede apuntar en «Plan to watch» sin perder la
 * fecha en que se vio, y `ClienteSimkl.anadirAPendientes` no lo mueve. Aquí se sabe antes de intentarlo, con lo
 * guardado en el aparato y sin pedir nada: las películas y series vistas enteras (la marca de los carteles, que lleva
 * también lo marcado en el móvil que aún no ha subido) y las series con algo visto. Con Trakt, nunca: allí se puede
 * apuntar lo visto.
 */
class YaVistoEnSimkl @Inject constructor(
    private val cuenta: EstadoCuenta,
    private val vistos: RepositorioVistos,
    private val historial: HistorialGuardado,
) : NoSeApunta {

    override suspend fun es(titulo: Titulo): Boolean {
        if (cuenta.servicio.first() != Servicio.SIMKL) return false
        return yaVisto(titulo, vistos.claves.first(), historial.leer())
    }

    companion object {
        /**
         * [titulo] está entre las [claves] vistas, o es una serie que el [historial] guardado tiene con algo visto y
         * que no está ya en «Plan to watch» (esa ya sale en Mi lista).
         */
        fun yaVisto(titulo: Titulo, claves: Set<String>, historial: HistorialCuenta?): Boolean {
            if (titulo.clave in claves) return true
            if (titulo.tipo != Tipo.SERIE) return false
            val tmdb = titulo.ids.tmdb
            val imdb = titulo.ids.imdb
            return historial?.vistos.orEmpty().any {
                it.serie && it.estado != PENDIENTE && ((tmdb != null && it.tmdb == tmdb) || (imdb != null && it.imdb == imdb)) &&
                    LoVisto.episodiosVistos(it.episodios, it.recientes).any { (t, _) -> t > 0 }
            }
        }

        private const val PENDIENTE = "plantowatch"
    }
}
