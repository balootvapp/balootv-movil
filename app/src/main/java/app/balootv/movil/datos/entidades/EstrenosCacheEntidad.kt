package app.balootv.movil.datos.entidades

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Los estrenos de las series vistas que pueden seguir, una sola fila: la lista de `SerieEstrenos` en JSON de
 * kotlinx-serialization. `pedidoEn` en milisegundos desde 1970 (UTC): se piden otra vez cuando es otro día de Madrid.
 */
@Entity(tableName = "estrenos_cache")
data class EstrenosCacheEntidad(
    @PrimaryKey val id: Int = UNICA,
    val json: String,
    val pedidoEn: Long,
) {
    companion object {
        const val UNICA = 1
    }
}
