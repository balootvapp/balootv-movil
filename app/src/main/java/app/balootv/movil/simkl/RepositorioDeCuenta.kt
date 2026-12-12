package app.balootv.movil.simkl

import app.balootv.movil.dominio.Guardado
import app.balootv.movil.dominio.Inicio
import app.balootv.movil.dominio.ListaPersonal
import app.balootv.movil.dominio.Pendiente
import app.balootv.movil.dominio.Servicio
import app.balootv.movil.trakt.RepositorioTrakt
import app.balootv.movil.trakt.RepositorioTraktRed
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * El repositorio de la cuenta vinculada: lo guardado se lee siempre del mismo sitio (lo escriben los dos servicios
 * igual) y lo de refrescar va a Trakt o a SIMKL según cuál esté vinculado. Al cambiar de servicio lo guardado se vacía
 * (`CachesDeCuenta`), así que nunca se mezcla lo de uno con lo del otro.
 */
class RepositorioDeCuenta @Inject constructor(
    private val trakt: RepositorioTraktRed,
    private val simkl: RepositorioSimkl,
    private val cuenta: CuentaVinculada,
) : RepositorioTrakt {

    private suspend fun conSimkl(): Boolean = cuenta.servicio.first() == Servicio.SIMKL

    override fun inicio(): Flow<Inicio?> = trakt.inicio()

    override suspend fun refrescarInicio() = if (conSimkl()) simkl.refrescarInicio() else trakt.refrescarInicio()

    override suspend fun quitarDeSeguirViendo(clave: String) = trakt.quitarDeSeguirViendo(clave)

    override suspend fun quitarDeUltimos(clave: String) = trakt.quitarDeUltimos(clave)

    override fun pendientes(): Flow<List<Pendiente>> = trakt.pendientes()

    override fun listasGuardadas(): Flow<Guardado?> = trakt.listasGuardadas()

    override fun listasPersonales(): Flow<List<ListaPersonal>> = trakt.listasPersonales()

    override suspend fun refrescarListas() = if (conSimkl()) simkl.refrescarListas() else trakt.refrescarListas()
}
