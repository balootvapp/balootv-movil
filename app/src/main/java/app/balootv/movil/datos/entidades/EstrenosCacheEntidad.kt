package app.balootv.movil.datos.entidades

import androidx.room.Entity
import androidx.room.PrimaryKey
import app.balootv.cerebro.idioma.RegionContenido

/**
 * Los estrenos de las series vistas que pueden seguir, una fila por región: la lista de `SerieEstrenos` en JSON de
 * kotlinx-serialization. `pedidoEn` en milisegundos desde 1970 (UTC): se piden otra vez cuando es otro día de Madrid.
 */
@Entity(tableName = "estrenos_cache")
data class EstrenosCacheEntidad(
    @PrimaryKey val id: Int = UNICA,
    val json: String,
    val pedidoEn: Long,
) {
    companion object {
        /** La del castellano, la que había antes de las regiones. */
        const val UNICA = 1

        /** La fila de lo guardado en esa [region]. */
        fun id(region: RegionContenido): Int = UNICA + RegionContenido.TODAS.indexOf(region)
    }
}
