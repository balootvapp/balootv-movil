package app.balootv.movil.datos

import app.balootv.movil.dominio.RecienVistos
import javax.inject.Inject

/**
 * Lo guardado en el móvil que es de la cuenta de Trakt (Inicio, Mi lista…). Se vacía al desvincular y al vincular de
 * nuevo, porque la cuenta que venga puede ser otra. Las fichas de TMDB no son de nadie y se quedan.
 */
interface CachesDeCuenta {
    suspend fun vaciar()
}

/** En Room (y lo recién visto, en memoria). Cada tabla nueva que sea de la cuenta se vacía aquí. */
class CachesDeCuentaRoom @Inject constructor(
    private val inicio: InicioCacheDao,
    private val ideas: IdeasCacheDao,
    private val estrenos: EstrenosCacheDao,
    private val historial: HistorialDao,
    private val recien: RecienVistos,
) : CachesDeCuenta {
    override suspend fun vaciar() {
        recien.vaciar()
        inicio.borrarTodo()
        ideas.borrarTodo()
        estrenos.borrarTodo()
        historial.borrarTodo()
    }
}
