package app.balootv.movil.trakt

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import app.balootv.movil.BuildConfig
import app.balootv.movil.datos.CachesDeCuenta
import app.balootv.movil.datos.OperacionPendienteDao
import app.balootv.movil.dominio.AccionesLista
import app.balootv.movil.dominio.AccionesTitulo
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.dominio.RelojSistema
import kotlinx.coroutines.flow.first
import okhttp3.HttpUrl.Companion.toHttpUrl
import javax.inject.Singleton

/**
 * Trakt en Hilt: la sesión cifrada con el Keystore, el cliente OAuth sin autenticador y el de la API con él. Son dos
 * `OkHttpClient` separados a propósito (`AutenticadorTrakt`).
 */
@Module
@InstallIn(SingletonComponent::class)
object ModuloTrakt {

    @Provides @Singleton
    fun reloj(): Reloj = RelojSistema()

    @Provides @Singleton
    fun almacenSesion(@ApplicationContext contexto: Context, caches: CachesDeCuenta): AlmacenSesion = AlmacenSesion(
        PreferenceDataStoreFactory.create { contexto.preferencesDataStoreFile("trakt") },
        CifradorKeystore(),
        caches,
    )

    @Provides @Singleton
    fun traktOauthApi(): TraktOauthApi =
        Trakt.retrofit(Trakt.BASE.toHttpUrl(), Trakt.clienteOauth(BuildConfig.TRAKT_CLIENT_ID)).create(TraktOauthApi::class.java)

    @Provides @Singleton
    fun autenticadorTrakt(almacen: AlmacenSesion, oauth: TraktOauthApi, reloj: Reloj): AutenticadorTrakt =
        AutenticadorTrakt(almacen, oauth, BuildConfig.TRAKT_CLIENT_ID, BuildConfig.TRAKT_REDIRECT_URI, reloj)

    @Provides @Singleton
    fun traktApi(autenticador: AutenticadorTrakt): TraktApi =
        Trakt.retrofit(Trakt.BASE.toHttpUrl(), Trakt.clienteApi(BuildConfig.TRAKT_CLIENT_ID, autenticador))
            .create(TraktApi::class.java)

    /** Uno solo: guarda el cerrojo con el que se busca la lista «Recomendadas». */
    @Provides @Singleton
    fun repositorioTrakt(repositorio: RepositorioTraktRed): RepositorioTrakt = repositorio

    @Provides
    fun repositorioIdeas(repositorio: RepositorioIdeasRed): RepositorioIdeas = repositorio

    /** Una sola: su cerrojo separa lo que encolan las pantallas de lo que sube `SubidaTrabajo`. */
    @Provides @Singleton
    fun colaEscrituras(
        dao: OperacionPendienteDao,
        api: TraktApi,
        repositorio: RepositorioTrakt,
        almacen: AlmacenSesion,
        reloj: Reloj,
    ): ColaEscrituras = ColaEscrituras(
        dao,
        api,
        { almacen.sesion.first()?.usuario },
        reloj,
    )

    @Provides
    fun programadorSubida(programador: ProgramadorWorkManager): ProgramadorSubida = programador

    @Provides
    fun accionesLista(acciones: AccionesConCola): AccionesLista = acciones

    @Provides
    fun accionesTitulo(acciones: AccionesTituloConCola): AccionesTitulo = acciones

    @Provides
    fun listasDeTrakt(repo: RepositorioTrakt): ListasDeTrakt = ListasDeTrakt { clave ->
        repo.pendientes().first().any { it.titulo.clave == clave }
    }
}
