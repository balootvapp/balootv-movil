package app.balootv.movil.datos.entidades

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Una escritura que espera a subir a Trakt. [json] es la `Operacion` (con su progreso); [clave] la del título, para
 * sustituir y ordenar las de un mismo título; [creadaEn] en milisegundos desde 1970 (UTC). Una
 * [bloqueadaPorLimite] (420) no se vuelve a intentar hasta «Reintentar» en Mi lista. [usuario] es la cuenta
 * con la que se encoló (null si no se sabía): lo de otra cuenta no se sube a la vinculada. [servicio] es el de esa
 * cuenta (`Servicio.clave`; las de antes de SIMKL, `trakt`): lo encolado para uno no se sube al otro.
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
    @ColumnInfo(defaultValue = "trakt") val servicio: String = "trakt",
)
