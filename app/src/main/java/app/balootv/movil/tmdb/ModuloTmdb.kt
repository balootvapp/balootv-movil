package app.balootv.movil.tmdb

import app.balootv.cerebro.idioma.RegionContenido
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
import app.balootv.cerebro.catalogo.FuentePlataformas
import app.balootv.cerebro.catalogo.LogosPlataforma
import app.balootv.cerebro.catalogo.MasVistoPlataformas
import app.balootv.cerebro.catalogo.NotasCarteles
import app.balootv.cerebro.carteles.ClienteFichas
import app.balootv.cerebro.carteles.DatosCarteles
import app.balootv.cerebro.carteles.FichasCarteles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import app.balootv.cerebro.catalogo.ClienteNotasImdb
import app.balootv.cerebro.catalogo.ClienteTraktMasVisto
import app.balootv.cerebro.catalogo.FuenteMasVisto
import app.balootv.cerebro.catalogo.FuenteTmdb
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import app.balootv.cerebro.nota.AlmacenClaveMdblist
import app.balootv.cerebro.nota.ClienteMdblist
import app.balootv.cerebro.nota.EstadoMdblist
import app.balootv.cerebro.nota.NotasWebs
import app.balootv.movil.carteles.ClaveMdblistGuardada
import app.balootv.movil.trakt.Cifrador
import javax.inject.Named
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
        fun logos(plataformas: FuentePlataformas): LogosPlataforma = LogosPlataforma(plataformas)

        /** En qué plataformas está cada título: un solo cliente, con su caché, para los logos y lo más visto. */
        @Provides @Singleton
        fun fuentePlataformas(@ApplicationContext contexto: Context): FuentePlataformas =
            ClienteTmdbPlataformas.deLaApp(OkHttpClient(), contexto.cacheDir, BuildConfig.TMDB_API_KEY)

        /**
         * «Lo más visto del mes» de cada plataforma, para cuando se filtra por una: se hace por detrás, una vez al día,
         * y se guarda en los datos de la app.
         */
        @Provides @Singleton
        fun masVistoPlataformas(
            @ApplicationContext contexto: Context, trakt: FuenteMasVisto, plataformas: FuentePlataformas, tmdb: FuenteTmdb,
        ): MasVistoPlataformas = MasVistoPlataformas.deLaApp(trakt, plataformas, tmdb, contexto.filesDir)

        /**
         * La nota de IMDb de los carteles: el id de IMDb de TMDB y la nota de Cinemeta, guardados días en la caché. Si
         * se pide o no lo decide el estilo elegido en Ajustes › Catálogo › «Carteles».
         */
        @Provides @Singleton
        fun notasCarteles(@ApplicationContext contexto: Context): NotasCarteles =
            NotasCarteles(ClienteNotasImdb.deLaApp(OkHttpClient(), contexto.cacheDir, BuildConfig.TMDB_API_KEY), activa = { true })

        /**
         * Lo que llevan escrito los carteles con estilo: la ficha de TMDB de cada título (cartel sin letras, logotipo,
         * género y año), una por región, guardada en los datos de la app, y la nota de IMDb. Todos los carteles llevan número de TMDB,
         * así que no hace falta buscar la pareja de un id de IMDb.
         */
        @Provides @Singleton
        fun datosCarteles(@ApplicationContext contexto: Context, notas: NotasCarteles, webs: NotasWebs): DatosCarteles {
            fun fichas(region: RegionContenido) = FichasCarteles(
                ClienteFichas(OkHttpClient(), BuildConfig.TMDB_API_KEY, tmdbDe = { _, _ -> null }, region = region)::leer,
                File(contexto.filesDir, region.fichero("fichas_carteles.json")),
                ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            )
            return DatosCarteles(
                fichas = fichas(RegionContenido.CASTELLANO),
                notas = notas,
                webs = webs,
                conClave = { webs.estado.value != EstadoMdblist.SIN_CLAVE },
                fichasDe = ::fichas,
            )
        }

        @Provides @Singleton
        fun clienteMdblist(): ClienteMdblist = ClienteMdblist(OkHttpClient())

        /** Las notas de las demás webs («Tus webs»), que llegan con la clave de MDBList de la persona; guardadas en los datos de la app. */
        @Provides @Singleton
        fun notasWebs(@ApplicationContext contexto: Context, cliente: ClienteMdblist): NotasWebs = NotasWebs(
            cliente::leer, File(contexto.filesDir, "notas_webs.json"), ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        )

        /** La clave de MDBList, cifrada en el almacén de las claves de los servicios. */
        @Provides @Singleton
        fun claveMdblist(@Named("torbox") datos: DataStore<Preferences>, cifrador: Cifrador): AlmacenClaveMdblist = ClaveMdblistGuardada(datos, cifrador)
    }
}
