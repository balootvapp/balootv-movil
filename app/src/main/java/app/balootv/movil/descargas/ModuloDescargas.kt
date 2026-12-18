package app.balootv.movil.descargas

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ModuloDescargas {
    @Binds abstract fun programador(p: ProgramadorWorkManagerDescargas): ProgramadorDescargas
    @Binds abstract fun permisoNotificaciones(p: PermisoAndroid): PermisoNotificaciones

    companion object {
        /** La carpeta propia de la app en el almacenamiento grande (sin permisos; se va al desinstalar). */
        @Provides @Singleton @Named("descargas")
        fun carpeta(@ApplicationContext contexto: Context): File =
            File(contexto.getExternalFilesDir(null) ?: contexto.filesDir, "descargas")
    }
}
