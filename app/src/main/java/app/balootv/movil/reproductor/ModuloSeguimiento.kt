package app.balootv.movil.reproductor

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import app.balootv.movil.trakt.Cifrador
import app.balootv.movil.trakt.CifradorKeystore
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ModuloSeguimiento {
    @Binds abstract fun seguimiento(s: SeguimientoDeCuenta): Seguimiento
    @Binds abstract fun buscadorSiguiente(s: SeguimientoTrakt): BuscadorSiguiente

    companion object {
        @Provides @Singleton @Named("torbox")
        fun torbox(@ApplicationContext contexto: Context): DataStore<Preferences> =
            PreferenceDataStoreFactory.create { contexto.preferencesDataStoreFile("torbox") }

        @Provides @Singleton
        fun cifrador(): Cifrador = CifradorKeystore()

        @Provides @Singleton @Named("puntos")
        fun puntos(@ApplicationContext contexto: Context): DataStore<Preferences> =
            PreferenceDataStoreFactory.create { contexto.preferencesDataStoreFile("puntos") }
    }
}
