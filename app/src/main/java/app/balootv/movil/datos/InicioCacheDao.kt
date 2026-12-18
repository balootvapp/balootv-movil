package app.balootv.movil.datos

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.balootv.movil.datos.entidades.InicioCacheEntidad
import kotlinx.coroutines.flow.Flow

/** La caché de Inicio y de las listas. Es una interfaz para que las pruebas JVM usen un doble en memoria. */
@Dao
interface InicioCacheDao {

    @Query("SELECT * FROM inicio_cache WHERE clave = :clave")
    fun leer(clave: String): Flow<InicioCacheEntidad?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardar(entidad: InicioCacheEntidad)

    /** Al desvincular (`CachesDeCuenta`): todo esto es de la cuenta. */
    @Query("DELETE FROM inicio_cache")
    suspend fun borrarTodo()

    /** Deja lo guardado como está (y su `guardadoEn`), solo marcado; si no hay nada, no hace nada. */
    @Query("UPDATE inicio_cache SET sinConexion = 1 WHERE clave = :clave")
    suspend fun marcarSinConexion(clave: String)
}
