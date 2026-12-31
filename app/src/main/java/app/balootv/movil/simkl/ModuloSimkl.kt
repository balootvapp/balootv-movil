package app.balootv.movil.simkl

import android.content.Context
import android.widget.Toast
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import app.balootv.cerebro.simkl.ClienteSimkl
import app.balootv.cerebro.simkl.ConfigSimkl
import app.balootv.cerebro.simkl.VinculoSimkl
import app.balootv.movil.BuildConfig
import app.balootv.movil.datos.ApuntadoDao
import app.balootv.movil.datos.CachesDeCuenta
import app.balootv.movil.dominio.EstadoApuntado
import app.balootv.movil.dominio.NoSeApunta
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.trakt.AlmacenSesion
import app.balootv.movil.trakt.AvisoVinculacion
import app.balootv.movil.trakt.CifradorKeystore
import app.balootv.movil.trakt.ColaEscrituras
import app.balootv.movil.trakt.EstadoCuenta
import app.balootv.movil.trakt.ProgramadorSubida
import app.balootv.movil.trakt.RepositorioVistos
import app.balootv.movil.trakt.TraktOauthApi
import app.balootv.movil.trakt.VistosGuardados
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/**
 * SIMKL en Hilt: su sesión cifrada (otro DataStore, la misma clave del Keystore que Trakt) y un solo cliente, que es
 * quien renueva la sesión (dos a la vez se cortarían entre sí). Sin `SIMKL_CLIENT_ID` al compilar, SIMKL sale como no
 * disponible y no se llama a nada.
 */
@Module
@InstallIn(SingletonComponent::class)
object ModuloSimkl {

    @Provides @Singleton
    fun configSimkl(): ConfigSimkl = ConfigSimkl(BuildConfig.SIMKL_CLIENT_ID, "movil", BuildConfig.VERSION_NAME)

    @Provides @Singleton
    fun almacenSimkl(@ApplicationContext contexto: Context, caches: CachesDeCuenta): AlmacenSimkl = AlmacenSimkl(
        PreferenceDataStoreFactory.create { contexto.preferencesDataStoreFile("simkl") },
        CifradorKeystore(),
        caches,
    )

    @Provides @Singleton
    fun clienteSimkl(config: ConfigSimkl, almacen: AlmacenSimkl): ClienteSimkl = ClienteSimkl(
        config,
        almacen,
        http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build(),
    )

    @Provides @Singleton
    fun cuentaVinculada(trakt: AlmacenSesion, simkl: AlmacenSimkl): CuentaVinculada = CuentaVinculada(trakt, simkl)

    /**
     * Una sola, en el ámbito de la aplicación: la espera del código sigue al salir de la pantalla. En el hilo principal,
     * como las pantallas que la leen.
     */
    @Provides @Singleton
    fun vinculaciones(
        @ApplicationContext contexto: Context,
        oauth: TraktOauthApi,
        sesionTrakt: AlmacenSesion,
        sesionSimkl: AlmacenSimkl,
        reloj: Reloj,
        config: ConfigSimkl,
        cliente: ClienteSimkl,
        cuenta: CuentaVinculada,
        cola: ColaEscrituras,
        subida: ProgramadorSubida,
        aviso: AvisoVinculacion,
    ): Vinculaciones = Vinculaciones(
        oauth, BuildConfig.TRAKT_CLIENT_ID, sesionTrakt, config.disponible, VinculoSimkl(cliente)::vincular, sesionSimkl,
        reloj, cuenta, cola, subida, aviso, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        avisar = { Toast.makeText(contexto, it, Toast.LENGTH_LONG).show() },
    )

    /** Lo que miran Inicio, Mi lista y la ficha: la cuenta vinculada, sea cual sea. */
    @Provides
    fun estadoCuenta(cuenta: CuentaVinculada): EstadoCuenta = cuenta

    /** Lo que SIMKL no apunta porque ya está visto deja de estar apuntado en el móvil. */
    @Provides
    fun subidaSimkl(cliente: ClienteSimkl, apuntados: ApuntadoDao): SubidaSimkl = SubidaSimkl(cliente) { tipo, tmdbId ->
        apuntados.porTmdb(tipo, tmdbId)?.takeIf { it.estado == EstadoApuntado.PENDIENTE }?.let { apuntados.cambiarEstado(it.id, EstadoApuntado.QUITADA) }
    }

    @Provides
    fun noSeApunta(regla: YaVistoEnSimkl): NoSeApunta = regla

    @Provides
    fun vistosGuardados(vistos: RepositorioVistos): VistosGuardados = vistos
}
