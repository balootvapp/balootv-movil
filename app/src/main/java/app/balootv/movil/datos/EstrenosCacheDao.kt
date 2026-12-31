package app.balootv.movil.datos

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.balootv.movil.datos.entidades.EstrenosCacheEntidad
import kotlinx.coroutines.flow.Flow

/** La caché de estrenos. Es una interfaz para que las pruebas JVM usen un doble en memoria. */
@Dao
interface EstrenosCacheDao {

    @Query("SELECT * FROM estrenos_cache WHERE id = :id")
    fun leer(id: Int): Flow<EstrenosCacheEntidad?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardar(entidad: EstrenosCacheEntidad)

    /** Al desvincular (`CachesDeCuenta`): lo visto es de la cuenta. */
    @Query("DELETE FROM estrenos_cache")
    suspend fun borrarTodo()
}
