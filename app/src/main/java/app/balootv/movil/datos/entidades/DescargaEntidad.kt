package app.balootv.movil.datos.entidades

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Una película o un episodio descargado o por descargar. [id] es `PeticionReproduccion.clave`
 * (`m:tt…` o `e:tt…:t:e`): una sola vez cada cosa. [peticion] es la petición de reproducción en JSON, para verla sin
 * red. [estado] es el nombre de `EstadoDescarga`. Los ficheros viven en la carpeta propia de la app.
 */
@Entity(tableName = "descargas")
data class DescargaEntidad(
    @PrimaryKey val id: String,
    val tmdbId: Int,
    val serie: Boolean,
    val titulo: String,
    val temporada: Int?,
    val episodio: Int?,
    val nombreEpisodio: String?,
    val cartel: String?,
    val peticion: String,
    val estado: String,
    val causa: String?,
    val urlAddon: String?,
    val fuente: String?,
    val bytesTotales: Long?,
    val bytesBajados: Long,
    val fichero: String?,
    val subtitulos: String?,
    val cartelLocal: String?,
    val creadaEn: Long,
)
