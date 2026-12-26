package app.balootv.movil.estrenos

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Los estrenos en Hilt: la fuente de red y el repositorio con su caché en Room. */
@Module
@InstallIn(SingletonComponent::class)
object ModuloEstrenos {

    @Provides
    fun fuenteEstrenos(fuente: FuenteEstrenosRed): FuenteEstrenos = fuente

    @Provides
    fun repositorioEstrenos(repositorio: RepositorioEstrenosRoom): RepositorioEstrenos = repositorio
}
