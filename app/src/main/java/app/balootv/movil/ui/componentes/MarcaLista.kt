package app.balootv.movil.ui.componentes

import androidx.compose.runtime.compositionLocalOf
import app.balootv.movil.datos.ApuntadoDao
import app.balootv.movil.datos.aDominio
import app.balootv.movil.dominio.EnTuLista
import app.balootv.movil.trakt.ColaEscrituras
import app.balootv.movil.trakt.EstadoCuenta
import app.balootv.movil.trakt.RepositorioTrakt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * Las claves de lo que está en Mi lista ([EnTuLista]), para la marca de los carteles. Las pone `MainActivity` una vez
 * para toda la app; cada cartel solo mira si su clave está dentro.
 */
val LocalEnTuLista = compositionLocalOf<Set<String>> { emptySet() }

/** Las claves de lo visto (`RepositorioVistos`), para la marca de «visto» de los carteles; como [LocalEnTuLista]. */
val LocalVistos = compositionLocalOf<Set<String>> { emptySet() }

/** Lo guardado de la cuenta y del móvil, cruzado en memoria cada vez que cambia algo (no hay lecturas por cartel). */
class ClavesEnTuLista @Inject constructor(
    repo: RepositorioTrakt,
    apuntados: ApuntadoDao,
    cola: ColaEscrituras,
    cuenta: EstadoCuenta,
) {
    val claves: Flow<Set<String>> = combine(
        combine(cuenta.servicio, cuenta.caducada) { servicio, caducada -> servicio != null && !caducada },
        combine(repo.pendientes(), repo.listasPersonales(), repo.listasGuardadas(), ::Triple),
        apuntados.todas().map { lista -> lista.map { it.aDominio() } },
        cola.clavesPorSubir(),
    ) { conCuenta, (pendientes, personales, guardado), locales, porSubir ->
        EnTuLista.claves(conCuenta, pendientes, personales, locales, porSubir, guardado)
    }.distinctUntilChanged().flowOn(Dispatchers.Default)
}
