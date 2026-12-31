package app.balootv.movil.episodios

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.HttpUrl.Companion.toHttpUrl
import javax.inject.Singleton

/** Cinemeta y los repositorios de episodios y de notas en Hilt. */
@Module
@InstallIn(SingletonComponent::class)
abstract class ModuloEpisodios {

    @Binds
    abstract fun repositorioEpisodios(repositorio: RepositorioEpisodiosRed): RepositorioEpisodios

    @Binds
    abstract fun vistosDeSimkl(vistos: app.balootv.movil.simkl.VistosDeSimklGuardados): VistosDeSimkl

    @Binds
    abstract fun repositorioNotas(repositorio: RepositorioNotasCinemeta): RepositorioNotas

    companion object {
        @Provides @Singleton
        fun cinemetaApi(): CinemetaApi =
            Cinemeta.retrofit(Cinemeta.BASE.toHttpUrl(), Cinemeta.cliente()).create(CinemetaApi::class.java)
    }
}
