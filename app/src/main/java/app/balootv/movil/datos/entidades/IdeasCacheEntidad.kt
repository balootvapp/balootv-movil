package app.balootv.movil.datos.entidades

import androidx.room.Entity
import androidx.room.PrimaryKey
import app.balootv.cerebro.idioma.RegionContenido

/**
 * Lo último que se leyó de Trakt para Ideas, una fila por región: lo que dio Trakt, sin componer, en JSON de
 * kotlinx-serialization. `refrescadaEn` en milisegundos desde 1970 (UTC); `sinConexion` dice que el último intento de
 * refrescar no llegó.
 */
@Entity(tableName = "ideas_cache")
data class IdeasCacheEntidad(
    @PrimaryKey val id: Int = UNICA,
    val json: String,
    val refrescadaEn: Long,
    val sinConexion: Boolean,
) {
    companion object {
        /** La del castellano, la que había antes de las regiones. */
        const val UNICA = 1

        /** La fila de lo guardado en esa [region]. */
        fun id(region: RegionContenido): Int = UNICA + RegionContenido.TODAS.indexOf(region)
    }
}
