package app.balootv.movil.historial

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class ModuloHistorial {

    @Binds
    abstract fun repositorioHistorial(repositorio: RepositorioHistorialRoom): RepositorioHistorial
}
