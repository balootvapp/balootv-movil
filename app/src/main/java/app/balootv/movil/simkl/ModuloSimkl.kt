package app.balootv.movil.simkl

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import app.balootv.cerebro.simkl.ClienteSimkl
import app.balootv.cerebro.simkl.ConfigSimkl
import app.balootv.movil.BuildConfig
import app.balootv.movil.datos.CachesDeCuenta
import app.balootv.movil.trakt.AlmacenSesion
import app.balootv.movil.trakt.CifradorKeystore
import app.balootv.movil.trakt.EstadoCuenta
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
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

    /** Lo que miran Inicio, Mi lista y la ficha: la cuenta vinculada, sea cual sea. */
    @Provides
    fun estadoCuenta(cuenta: CuentaVinculada): EstadoCuenta = cuenta

    @Provides
    fun subidaSimkl(cliente: ClienteSimkl): SubidaSimkl = SubidaSimkl(cliente)
}
