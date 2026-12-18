package app.balootv.movil.datos

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import app.balootv.movil.datos.entidades.OperacionPendienteEntidad
import kotlinx.coroutines.flow.Flow

/** La cola de escrituras a Trakt o SIMKL, por orden de llegada. Es una interfaz para que las pruebas JVM usen un doble. */
@Dao
interface OperacionPendienteDao {

    @Query("SELECT * FROM operaciones_pendientes ORDER BY id")
    suspend fun todas(): List<OperacionPendienteEntidad>

    @Query("SELECT * FROM operaciones_pendientes ORDER BY id")
    fun observar(): Flow<List<OperacionPendienteEntidad>>

    @Query("SELECT * FROM operaciones_pendientes WHERE id = :id")
    suspend fun porId(id: Long): OperacionPendienteEntidad?

    @Query("SELECT * FROM operaciones_pendientes WHERE clave = :clave ORDER BY id")
    suspend fun porClave(clave: String): List<OperacionPendienteEntidad>

    @Insert
    suspend fun insertar(entidad: OperacionPendienteEntidad): Long

    @Update
    suspend fun actualizar(entidad: OperacionPendienteEntidad)

    @Query("DELETE FROM operaciones_pendientes WHERE id = :id")
    suspend fun borrar(id: Long)

    @Query("UPDATE operaciones_pendientes SET bloqueadaPorLimite = 0")
    suspend fun desbloquear()

    /** Lo encolado con otra cuenta del mismo [servicio]; lo que no sabe de qué cuenta es (null) y lo del otro se quedan. */
    @Query("DELETE FROM operaciones_pendientes WHERE servicio = :servicio AND usuario IS NOT NULL AND usuario != :usuario")
    suspend fun borrarDeOtraCuenta(usuario: String, servicio: String): Int

    /** Las que se pueden subir ya (no bloqueadas por el límite de Trakt). */
    @Query("SELECT COUNT(*) FROM operaciones_pendientes WHERE bloqueadaPorLimite = 0")
    suspend fun porSubir(): Int

    /** Los títulos (`Titulo.clave`) con algo aún por subir, para marcarlos en Mi lista. */
    @Query("SELECT DISTINCT clave FROM operaciones_pendientes")
    fun claves(): Flow<List<String>>

    /** Las que Trakt no admitió por el límite de la cuenta, para la banda de Mi lista. */
    @Query("SELECT COUNT(*) FROM operaciones_pendientes WHERE bloqueadaPorLimite = 1")
    fun bloqueadas(): Flow<Int>
}
