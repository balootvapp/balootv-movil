package app.balootv.movil.simkl

import app.balootv.movil.dominio.Guardado
import app.balootv.movil.dominio.Inicio
import app.balootv.movil.dominio.ListaPersonal
import app.balootv.movil.dominio.Pendiente
import app.balootv.movil.dominio.Servicio
import app.balootv.movil.trakt.RepositorioTrakt
import app.balootv.movil.trakt.RepositorioTraktRed
import app.balootv.movil.trakt.RepositorioVistos
import kotlinx.coroutines.CancellationException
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
    private val vistos: RepositorioVistos,
) : RepositorioTrakt {

    private suspend fun conSimkl(): Boolean = cuenta.servicio.first() == Servicio.SIMKL

    override fun inicio(): Flow<Inicio?> = trakt.inicio()

    override suspend fun refrescarInicio() {
        if (conSimkl()) simkl.refrescarInicio() else trakt.refrescarInicio()
        refrescarVistos()
        listasSiNuncaSeLeyeron()
    }

    /**
     * Recién vinculada la cuenta, Mi lista no se ha leído nunca y los carteles de Inicio y del catálogo no llevaban la
     * marca «en tu lista» hasta abrir esa pestaña. Se lee una vez aquí, sin estropear Inicio si falla; después, como
     * siempre, al entrar en Mi lista y tras cada subida.
     */
    private suspend fun listasSiNuncaSeLeyeron() {
        if (trakt.listasGuardadas().first() != null) return
        try {
            refrescarListas()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    override suspend fun quitarDeSeguirViendo(clave: String) {
        // SIMKL no oculta series: se recuerda aquí, para que su siguiente no vuelva al refrescar.
        if (conSimkl()) simkl.quitarSiguiente(clave)
        trakt.quitarDeSeguirViendo(clave)
    }

    override suspend fun quitarDeUltimos(clave: String) = trakt.quitarDeUltimos(clave)

    override fun pendientes(): Flow<List<Pendiente>> = trakt.pendientes()

    override fun listasGuardadas(): Flow<Guardado?> = trakt.listasGuardadas()

    override fun listasPersonales(): Flow<List<ListaPersonal>> = trakt.listasPersonales()

    override suspend fun refrescarListas() {
        if (conSimkl()) simkl.refrescarListas() else trakt.refrescarListas()
        refrescarVistos()
    }

    /**
     * Con SIMKL, además, lo visto: los ✓ de los episodios y «Vista» salen de lo guardado, que solo se bajaba al refrescar
     * Inicio, así que después de marcar una serie la ficha seguía enseñando lo de antes. Trakt se pregunta al abrirla.
     */
    override suspend fun refrescarTrasSubir() {
        if (conSimkl()) {
            try {
                simkl.refrescarInicio()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
        refrescarListas()
    }

    /**
     * Lo visto, para la marca de los carteles: después de lo principal y sin estropearlo; si falla, se
     * queda lo guardado y se vuelve a intentar en el siguiente refresco.
     */
    private suspend fun refrescarVistos() {
        try {
            vistos.refrescar()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }
}
