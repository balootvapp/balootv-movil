package app.balootv.movil.datos.entidades

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Lo último que se leyó de Trakt, por `clave` (`inicio`, `pendientes`), con el sufijo de su región si no es el castellano, en JSON de
 * kotlinx-serialization. `guardadoEn` en milisegundos desde 1970 (UTC) es cuándo se habló con Trakt por última vez;
 * `sinConexion` dice que el último intento de refrescar no llegó.
 */
@Entity(tableName = "inicio_cache")
data class InicioCacheEntidad(
    @PrimaryKey val clave: String,
    val json: String,
    val guardadoEn: Long,
    val sinConexion: Boolean,
)
