package app.balootv.movil.datos.entidades

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import app.balootv.movil.dominio.EstadoApuntado
import app.balootv.movil.dominio.Tipo

/**
 * Un título apuntado en Mi lista desde el móvil. Los `enum` van por su nombre (Room lo hace solo); `fecha` en
 * milisegundos desde 1970 (UTC). No es caché de la cuenta: no se vacía al desvincular.
 */
@Entity(tableName = "apuntados", indices = [Index("tipo", "tmdbId")])
data class ApuntadoEntidad(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val tipo: Tipo,
    val tmdbId: Int,
    val titulo: String,
    val fecha: Long,
    val estado: EstadoApuntado,
)
