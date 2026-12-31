package app.balootv.movil.datos.entidades

import androidx.room.Entity
import app.balootv.movil.dominio.Tipo

/**
 * Una ficha de TMDB guardada: el `Titulo` en JSON de kotlinx-serialization. `guardadoEn` en milisegundos desde
 * 1970 (UTC); la caduca `RepositorioTitulosTmdb` a los 7 días.
 */
@Entity(tableName = "fichas", primaryKeys = ["tipo", "tmdbId", "region"])
data class FichaCacheEntidad(
    val tipo: Tipo,
    val tmdbId: Int,
    val json: String,
    val guardadoEn: Long,
    /** `RegionContenido.enClave`: vacía en castellano. */
    val region: String = "",
)
