package app.balootv.movil.simkl

import app.balootv.cerebro.textos.Frases
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.dominio.Servicio
import app.balootv.movil.trakt.AlmacenSesion
import app.balootv.movil.trakt.AvisoVinculacion
import app.balootv.movil.trakt.ColaEscrituras
import app.balootv.movil.trakt.EstadoVinculacion
import app.balootv.movil.trakt.ProgramadorSubida
import app.balootv.movil.trakt.TraktOauthApi
import app.balootv.movil.trakt.Vinculacion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

/**
 * La vinculación de Trakt y la de SIMKL, una sola para toda la app: una vez pedido el código se sigue preguntando en
 * [ambito] aunque se salga de la pantalla, hasta que se vincula, caduca o se pide otro. Muere con el proceso, sin
 * trabajo en segundo plano. Una espera a la vez: pedir el código de un servicio cancela la del otro, y desvincular
 * cancela la que haya.
 */
class Vinculaciones(
    oauth: TraktOauthApi,
    traktClientId: String,
    sesionTrakt: AlmacenSesion,
    simklDisponible: Boolean,
    vincularSimkl: Vincular,
    private val sesionSimkl: AlmacenSimkl,
    reloj: Reloj,
    cuenta: CuentaVinculada,
    cola: ColaEscrituras,
    subida: ProgramadorSubida,
    aviso: AvisoVinculacion,
    ambito: CoroutineScope,
    /** Dice que ya está vinculada, esté donde esté la persona. */
    avisar: (texto: String) -> Unit,
) {
    private val trakt = Vinculacion(oauth, sesionTrakt, reloj, traktClientId, ambito) { usuario ->
        avisar(textoVinculada(usuario))
        // Uno a la vez: SIMKL, si estaba, se desvincula en este aparato.
        cuenta.traktVinculado()
        aviso.anotar(cola.olvidarOtrasCuentas(usuario, Servicio.TRAKT))
        subida.programar()
    }

    private val simkl = VinculacionSimkl(simklDisponible, vincularSimkl, ambito, reloj::ahora) { sesion ->
        // Trakt, si estaba, se desvincula; lo encolado con otra cuenta de SIMKL se descarta y lo demás se sube.
        cuenta.vincularSimkl(sesion)
        avisar(textoVinculada(sesion.usuario))
        sesion.cuenta?.let { aviso.anotar(cola.olvidarOtrasCuentas(it, Servicio.SIMKL)) }
        subida.programar()
    }

    val estadoTrakt: StateFlow<EstadoVinculacion> = trakt.estado
    val estadoSimkl: StateFlow<EstadoVinculacion> = simkl.estado

    /** Al entrar en la pantalla: el código que haya, si sigue valiendo, o uno nuevo. */
    fun abrirTrakt() {
        simkl.cancelar()
        trakt.abrir()
    }

    fun abrirSimkl() {
        trakt.cancelar()
        simkl.abrir()
    }

    /** «Pedir otro código»: sustituye la espera. */
    fun otroCodigoTrakt() {
        simkl.cancelar()
        trakt.empezar()
    }

    fun otroCodigoSimkl() {
        trakt.cancelar()
        simkl.empezar()
    }

    suspend fun desvincularTrakt() {
        simkl.cancelarYEsperar()
        trakt.desvincular()
    }

    suspend fun desvincularSimkl() {
        trakt.cancelarYEsperar()
        simkl.cancelarYEsperar()
        sesionSimkl.borrar()
    }

    companion object {
        /** El de la pantalla de vincular; sin nombre si el servicio no lo ha dado. */
        fun textoVinculada(usuario: String): String = Frases.cuentas.vinculadaComo(usuario.takeIf { it.isNotBlank() })
    }
}
