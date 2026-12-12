package app.balootv.movil.preferencias

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ModuloPreferencias {
    @Provides @Singleton
    fun almacenPreferencias(@ApplicationContext contexto: Context): AlmacenPreferencias =
        AlmacenPreferencias(
            PreferenceDataStoreFactory.create(migrations = listOf(AlmacenPreferencias.MigracionModoAvanzado)) {
                contexto.preferencesDataStoreFile("preferencias")
            },
        )
}
