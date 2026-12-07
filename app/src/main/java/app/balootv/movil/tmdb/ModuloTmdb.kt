package app.balootv.movil.tmdb

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import app.balootv.movil.BuildConfig
import app.balootv.cerebro.catalogo.ClienteTmdbCatalogo
import app.balootv.cerebro.catalogo.FuenteTmdb
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.File
import javax.inject.Singleton

/** TMDB en Hilt: un cliente con caché en disco de 20 MB, como la tele, y los repositorios de fichas y sagas. */
@Module
@InstallIn(SingletonComponent::class)
abstract class ModuloTmdb {

    @Binds
    abstract fun repositorioTitulos(repositorio: RepositorioTitulosTmdb): RepositorioTitulos

    @Binds
    abstract fun datosFuentes(datos: DatosFuentesTmdb): DatosFuentes

    @Binds
    abstract fun repositorioSagas(repositorio: RepositorioSagasRed): RepositorioSagas

    @Binds
    abstract fun repositorioPoscreditos(repositorio: RepositorioPoscreditosRed): RepositorioPoscreditos

    companion object {
        @Provides @Singleton
        fun tmdbApi(@ApplicationContext contexto: Context): TmdbApi {
            val cache = Cache(File(contexto.cacheDir, "tmdb"), 20L * 1024 * 1024)
            return Tmdb.retrofit(Tmdb.BASE.toHttpUrl(), Tmdb.cliente(BuildConfig.TMDB_API_KEY, cache))
                .create(TmdbApi::class.java)
        }

        /** Las filas del catálogo (Buscar sin nada escrito): `discover` de TMDB con su propia caché, como en Windows. */
        @Provides @Singleton
        fun fuenteCatalogo(@ApplicationContext contexto: Context): FuenteTmdb =
            ClienteTmdbCatalogo.deLaApp(OkHttpClient(), contexto.cacheDir, BuildConfig.TMDB_API_KEY)
    }
}
