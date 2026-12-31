package app.balootv.movil.datos

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.balootv.movil.datos.entidades.FichaCacheEntidad
import app.balootv.movil.dominio.Tipo

/** La caché de fichas. Es una interfaz para que las pruebas JVM usen un doble en memoria. */
@Dao
interface FichaCacheDao {

    @Query("SELECT * FROM fichas WHERE tipo = :tipo AND tmdbId = :tmdbId AND region = :region")
    suspend fun leer(tipo: Tipo, tmdbId: Int, region: String): FichaCacheEntidad?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardar(ficha: FichaCacheEntidad)
}
