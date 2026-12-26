package app.balootv.movil.simkl

import app.balootv.cerebro.simkl.SesionSimkl
import app.balootv.movil.dominio.Servicio
import app.balootv.movil.trakt.AlmacenSesion
import app.balootv.movil.trakt.EstadoCuenta
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * El servicio vinculado en este aparato, Trakt o SIMKL, uno a la vez: vincular uno desvincula el otro aquí (en el otro
 * servicio no se toca nada). Sin ninguno, la app hace lo de siempre sin cuenta. Lo local (lo apuntado, el historial,
 * los puntos de reproducción) y la cola no se pierden al cambiar: lo encolado para uno no se sube al otro.
 */
class CuentaVinculada(
    private val trakt: AlmacenSesion,
    private val simkl: AlmacenSimkl,
) : EstadoCuenta {
    /** SIMKL si tiene sesión; si no, Trakt si la tiene; si no, null. */
    override val servicio: Flow<Servicio?> = combine(trakt.sesion, simkl.sesion) { t, s ->
        when {
            s != null -> Servicio.SIMKL
            t != null -> Servicio.TRAKT
            else -> null
        }
    }.distinctUntilChanged()

    /** La del servicio vinculado. */
    override val caducada: Flow<Boolean> = combine(servicio, trakt.caducada, simkl.caducada) { s, t, k ->
        when (s) {
            Servicio.SIMKL -> k
            Servicio.TRAKT -> t
            null -> false
        }
    }.distinctUntilChanged()

    /** El de la cola: a falta de cuenta, Trakt, como hasta ahora (lo encolado sin cuenta lo sube el primero que se vincule). */
    val servicioDeCola: Flow<Servicio> = servicio.map { it ?: Servicio.TRAKT }.distinctUntilChanged()

    /** La cuenta con la que se encola: el usuario de Trakt o `simkl:<id>`; null sin cuenta o sin nombre. */
    suspend fun cuenta(): String? = when (servicio.first()) {
        Servicio.SIMKL -> simkl.sesion.first()?.cuenta
        Servicio.TRAKT -> trakt.sesion.first()?.usuario
        null -> null
    }?.takeIf { it.isNotBlank() }

    /** SIMKL aprobó el código: fuera Trakt (si estaba) y lo guardado de la cuenta anterior; queda [sesion]. */
    suspend fun vincularSimkl(sesion: SesionSimkl) {
        if (trakt.sesion.first() != null) trakt.borrar()
        simkl.borrar()
        simkl.guardar(sesion)
    }

    /** Trakt ya guardó su sesión nueva: si SIMKL estaba, se desvincula aquí. */
    suspend fun traktVinculado() {
        if (simkl.sesion.first() != null) simkl.borrar()
    }
}
