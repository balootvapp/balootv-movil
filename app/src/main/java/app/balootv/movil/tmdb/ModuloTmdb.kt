package app.balootv.movil.tmdb

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import app.balootv.movil.BuildConfig
import app.balootv.cerebro.catalogo.AniListAnime
import app.balootv.cerebro.catalogo.ClienteTmdbCatalogo
import app.balootv.cerebro.catalogo.FuenteAnime
import app.balootv.cerebro.catalogo.ClienteTmdbPlataformas
import app.balootv.cerebro.catalogo.LogosPlataforma
import app.balootv.cerebro.catalogo.NotasCarteles
import app.balootv.cerebro.catalogo.ClienteNotasImdb
import app.balootv.cerebro.catalogo.ClienteTraktMasVisto
import app.balootv.cerebro.catalogo.FuenteMasVisto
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
    abstract fun repositorioPersonas(repositorio: RepositorioPersonasRed): RepositorioPersonas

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

        /** «Lo más visto del mes» de Películas y Series: la llamada pública de Trakt, sin cuenta, guardada un día. */
        @Provides @Singleton
        fun fuenteMasVisto(@ApplicationContext contexto: Context): FuenteMasVisto =
            ClienteTraktMasVisto.deLaApp(OkHttpClient(), contexto.cacheDir, BuildConfig.TRAKT_CLIENT_ID)

        /**
         * Las filas de Anime desde AniList (su API pública, sin cuenta), cruzadas con TMDB. Lo cruzado se guarda en los
         * datos de la app (no en la caché, que Android puede vaciar): una obra cruzada no se vuelve a buscar. Su propio
         * cliente de TMDB, para que las búsquedas del primer día no hagan esperar a las filas.
         */
        @Provides @Singleton
        fun fuenteAnime(@ApplicationContext contexto: Context): FuenteAnime = AniListAnime(
            AniListAnime.pedirPorHttp(OkHttpClient()),
            ClienteTmdbCatalogo.deLaApp(OkHttpClient(), contexto.cacheDir, BuildConfig.TMDB_API_KEY, "balootv_tmdb_anilist", 5),
            contexto.filesDir,
        )

        /** El logo de la plataforma en los carteles: lo que TMDB dice de cada título, guardado tres días. */
        @Provides @Singleton
        fun logos(@ApplicationContext contexto: Context): LogosPlataforma =
            LogosPlataforma(ClienteTmdbPlataformas.deLaApp(OkHttpClient(), contexto.cacheDir, BuildConfig.TMDB_API_KEY))

        /**
         * La nota de IMDb en los carteles: el id de IMDb de TMDB y la nota de Cinemeta, guardados días en la caché. Si
         * se pide o no lo decide el ajuste (`MainActivity` solo la pone con él encendido).
         */
        @Provides @Singleton
        fun notasCarteles(@ApplicationContext contexto: Context): NotasCarteles =
            NotasCarteles(ClienteNotasImdb.deLaApp(OkHttpClient(), contexto.cacheDir, BuildConfig.TMDB_API_KEY), activa = { true })
    }
}
