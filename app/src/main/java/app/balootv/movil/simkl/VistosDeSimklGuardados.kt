package app.balootv.movil.simkl

import app.balootv.cerebro.inicio.LoVisto
import app.balootv.movil.dominio.HistorialCuenta
import app.balootv.movil.dominio.Servicio
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.episodios.VistosDeSimkl
import app.balootv.movil.trakt.EstadoCuenta
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Los episodios vistos de una serie según SIMKL, de lo visto que Inicio ya guardó ([HistorialGuardado]): ninguna
 * petición, que la cuota de SIMKL es corta. Lo guardado antes de la 1.3.0 solo trae los episodios recientes; al bajarse
 * otra vez los trae todos.
 */
class VistosDeSimklGuardados @Inject constructor(
    private val cuenta: EstadoCuenta,
    private val historial: HistorialGuardado,
) : VistosDeSimkl {

    override suspend fun de(serie: Titulo): Set<Pair<Int, Int>>? {
        if (cuenta.servicio.first() != Servicio.SIMKL) return null
        return episodios(historial.leer() ?: return null, serie)
    }

    companion object {
        /** Lo visto de [serie] en [historial], por su id de TMDB o de IMDb; si SIMKL la da en varias filas, de todas. */
        fun episodios(historial: HistorialCuenta, serie: Titulo): Set<Pair<Int, Int>> =
            historial.vistos.filter { it.serie && it.es(serie) }.flatMapTo(HashSet()) { LoVisto.episodiosVistos(it.episodios, it.recientes) }
    }
}
