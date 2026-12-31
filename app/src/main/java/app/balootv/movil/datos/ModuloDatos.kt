package app.balootv.movil.datos

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ModuloDatos {

    @Provides @Singleton
    fun baseDatos(@ApplicationContext contexto: Context): BaseDatos =
        // Desde la 0.3.0, ni la debug borra la base al subir de versión: cada cambio de esquema lleva su migración
        //.
        Room.databaseBuilder(contexto, BaseDatos::class.java, "balootv.db").addMigrations(MIGRACION_10_11, MIGRACION_12_13).build()

    @Provides
    fun fichaCacheDao(base: BaseDatos): FichaCacheDao = base.fichas()

    @Provides
    fun inicioCacheDao(base: BaseDatos): InicioCacheDao = base.inicio()

    @Provides
    fun apuntadoDao(base: BaseDatos): ApuntadoDao = base.apuntados()

    @Provides
    fun operacionPendienteDao(base: BaseDatos): OperacionPendienteDao = base.operaciones()

    @Provides
    fun ideasCacheDao(base: BaseDatos): IdeasCacheDao = base.ideas()

    @Provides
    fun estrenosCacheDao(base: BaseDatos): EstrenosCacheDao = base.estrenos()

    @Provides
    fun historialDao(base: BaseDatos): HistorialDao = base.historial()

    @Provides
    fun descargaDao(base: BaseDatos): DescargaDao = base.descargas()

    @Provides
    fun cachesDeCuenta(caches: CachesDeCuentaRoom): CachesDeCuenta = caches

    @Provides
    fun guardaRecien(guarda: GuardaRecienEnCache): app.balootv.movil.dominio.GuardaRecien = guarda
}
