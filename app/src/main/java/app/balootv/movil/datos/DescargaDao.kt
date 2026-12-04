package app.balootv.movil.datos

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import app.balootv.movil.datos.entidades.DescargaEntidad
import kotlinx.coroutines.flow.Flow

/** Las descargas. Interfaz para que las pruebas JVM usen un doble en memoria. */
@Dao
interface DescargaDao {

    @Query("SELECT * FROM descargas ORDER BY creadaEn, id")
    fun observar(): Flow<List<DescargaEntidad>>

    @Query("SELECT * FROM descargas ORDER BY creadaEn, id")
    suspend fun todas(): List<DescargaEntidad>

    @Query("SELECT * FROM descargas WHERE id = :id")
    suspend fun porId(id: String): DescargaEntidad?

    /** La siguiente que toca bajar: la más antigua en cola (o una que se quedó a medias si la app murió). */
    @Query("SELECT * FROM descargas WHERE estado IN ('EN_COLA', 'BAJANDO') ORDER BY creadaEn, id LIMIT 1")
    suspend fun siguiente(): DescargaEntidad?

    /** Si ya existe, no se toca: pedir dos veces la misma no la reinicia. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertar(d: DescargaEntidad): Long

    @Update
    suspend fun actualizar(d: DescargaEntidad)

    @Query("UPDATE descargas SET bytesBajados = :bajados, bytesTotales = COALESCE(:total, bytesTotales) WHERE id = :id")
    suspend fun progreso(id: String, bajados: Long, total: Long?)

    @Query("UPDATE descargas SET estado = :estado, causa = :causa WHERE id = :id")
    suspend fun estado(id: String, estado: String, causa: String?)

    @Query("DELETE FROM descargas WHERE id = :id")
    suspend fun borrar(id: String)
}
