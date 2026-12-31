package app.balootv.movil.datos

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.balootv.movil.datos.entidades.IdeasCacheEntidad
import kotlinx.coroutines.flow.Flow

/** La caché de Ideas. Es una interfaz para que las pruebas JVM usen un doble en memoria. */
@Dao
interface IdeasCacheDao {

    @Query("SELECT * FROM ideas_cache WHERE id = :id")
    fun leer(id: Int): Flow<IdeasCacheEntidad?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardar(entidad: IdeasCacheEntidad)

    /** Al desvincular (`CachesDeCuenta`): Ideas es de la cuenta. */
    @Query("DELETE FROM ideas_cache")
    suspend fun borrarTodo()

    /** Deja lo guardado como está (y su `refrescadaEn`), solo marcado; si no hay nada, no hace nada. */
    @Query("UPDATE ideas_cache SET sinConexion = 1 WHERE id = :id")
    suspend fun marcarSinConexion(id: Int)
}
