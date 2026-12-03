package app.balootv.movil.datos.entidades

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Una escritura que espera a subir a Trakt. [json] es la `Operacion` (con su progreso); [clave] la del título, para
 * sustituir y ordenar las de un mismo título; [creadaEn] en milisegundos desde 1970 (UTC). Una
 * [bloqueadaPorLimite] (420) no se vuelve a intentar hasta «Reintentar» en Mi lista. [usuario] es la cuenta
 * de Trakt con la que se encoló (null si no se sabía): lo de otra cuenta no se sube a la vinculada.
 */
@Entity(tableName = "operaciones_pendientes", indices = [Index("clave")])
data class OperacionPendienteEntidad(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val clave: String,
    val json: String,
    val creadaEn: Long,
    val intentos: Int,
    val ultimoError: String?,
    val bloqueadaPorLimite: Boolean,
    val usuario: String?,
)
