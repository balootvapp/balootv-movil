package app.balootv.movil.datos

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.balootv.movil.datos.entidades.HistorialEntidad
import kotlinx.coroutines.flow.Flow

/** El historial guardado. Es una interfaz para que las pruebas JVM usen un doble en memoria. */
@Dao
interface HistorialDao {

    @Query("SELECT * FROM historial ORDER BY vistoEn DESC, id DESC")
    fun observar(): Flow<List<HistorialEntidad>>

    /** El `vistoEn` más reciente: desde ahí se pide lo nuevo. */
    @Query("SELECT MAX(vistoEn) FROM historial")
    suspend fun masReciente(): Long?

    /** Si el historial guardado tiene alguna vez de ese título. */
    @Query("SELECT EXISTS(SELECT 1 FROM historial WHERE tipo = :tipo AND tmdbId = :tmdbId)")
    fun tieneTitulo(tipo: String, tmdbId: Int): Flow<Boolean>

    @Query("SELECT * FROM historial WHERE id = :id")
    suspend fun porId(id: Long): HistorialEntidad?

    /** Lo que ya estaba se queda como estaba: Trakt repite la vez de `start_at`. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertar(entidades: List<HistorialEntidad>)

    @Query("DELETE FROM historial WHERE id = :id")
    suspend fun borrar(id: Long)

    /** Todas las veces de un título: «Marcar como no vista» lo quita entero de Trakt. */
    @Query("DELETE FROM historial WHERE tipo = :tipo AND tmdbId = :tmdbId")
    suspend fun borrarDeTitulo(tipo: String, tmdbId: Int)

    /** Al desvincular (`CachesDeCuenta`): lo visto es de la cuenta. */
    @Query("DELETE FROM historial")
    suspend fun borrarTodo()
}
