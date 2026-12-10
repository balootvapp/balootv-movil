package app.balootv.movil.datos

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import app.balootv.movil.datos.entidades.ApuntadoEntidad
import app.balootv.movil.dominio.Apuntado
import app.balootv.movil.dominio.EstadoApuntado
import app.balootv.movil.dominio.Tipo
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/** Lo apuntado en Mi lista desde el móvil. Es una interfaz para que las pruebas JVM usen un doble en memoria. */
@Dao
interface ApuntadoDao {

    @Query("SELECT * FROM apuntados WHERE estado = 'PENDIENTE' ORDER BY fecha DESC")
    fun pendientes(): Flow<List<ApuntadoEntidad>>

    /** También los vistos y quitados: Mi lista los oculta de lo que Trakt aún no sabe (hasta que suban). */
    @Query("SELECT * FROM apuntados ORDER BY fecha DESC")
    fun todas(): Flow<List<ApuntadoEntidad>>

    @Insert
    suspend fun insertar(entidad: ApuntadoEntidad): Long

    @Update
    suspend fun actualizar(entidad: ApuntadoEntidad)

    @Query("UPDATE apuntados SET estado = :estado WHERE id = :id")
    suspend fun cambiarEstado(id: Long, estado: EstadoApuntado)

    /** El más reciente de ese título, esté como esté. */
    @Query("SELECT * FROM apuntados WHERE tipo = :tipo AND tmdbId = :tmdbId ORDER BY fecha DESC LIMIT 1")
    suspend fun porTmdb(tipo: Tipo, tmdbId: Int): ApuntadoEntidad?
}

fun ApuntadoEntidad.aDominio(): Apuntado = Apuntado(id, tipo, tmdbId, titulo, Instant.ofEpochMilli(fecha), estado)

fun Apuntado.aEntidad(): ApuntadoEntidad = ApuntadoEntidad(id, tipo, tmdbId, titulo, fecha.toEpochMilli(), estado)
