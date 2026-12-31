package app.balootv.movil.estrenos

import android.content.Context
import app.balootv.cerebro.inicio.SeriesSinSeguir
import app.balootv.movil.tmdb.RepositorioTitulos
import app.balootv.movil.trakt.AlmacenSesion
import app.balootv.movil.trakt.TraktApi
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.SupervisorJob
import java.io.File
import javax.inject.Singleton

/** Los estrenos en Hilt: la fuente de red y el repositorio con su caché en Room. */
@Module
@InstallIn(SingletonComponent::class)
object ModuloEstrenos {

    @Provides
    fun fuenteEstrenos(fuente: FuenteEstrenosRed): FuenteEstrenos = fuente

    @Provides
    fun repositorioEstrenos(repositorio: RepositorioEstrenosRoom): RepositorioEstrenos = repositorio

    /**
     * Las series que se han dejado de seguir, en los ficheros de la app: no se van con la caché ni al cambiar de cuenta. Al
     * vincular Trakt se leen las que tenga apartadas y al desvincularla se suelta lo suyo.
     */
    @Provides @Singleton
    fun seriesSinSeguir(@ApplicationContext contexto: Context, api: TraktApi, almacen: AlmacenSesion, titulos: RepositorioTitulos): SeriesSinSeguir {
        val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val sinSeguir = SeriesSinSeguir(
            File(contexto.filesDir, "balootv_sin_seguir.json"), ApartadasEnTrakt(api) { almacen.sesion.first()?.usuario }, SeriesDeTmdbMovil(titulos), ambito,
        )
        ambito.launch { almacen.sesion.map { it?.usuario }.distinctUntilChanged().drop(1).collectLatest { sinSeguir.repasar(ya = true) } }
        return sinSeguir
    }

    @Provides
    fun noSeguidas(sinSeguir: SeriesSinSeguir): NoSeguidas = NoSeguidas { sinSeguir.numeros }
}
