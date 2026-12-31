package app.balootv.movil.datos.entidades

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Una vez que se vio algo, de `sync/history`. [id] es el de Trakt para esa vez (lo que borra
 * `sync/history/remove`); [tituloJson] es el `Titulo` con la ficha de TMDB, si la había al guardarlo. [tipo] es el
 * nombre de `Tipo`; [temporada], [numero] y [nombreEpisodio] solo en los episodios. [vistoEn] en milisegundos UTC.
 */
@Entity(tableName = "historial")
data class HistorialEntidad(
    @PrimaryKey val id: Long,
    val tipo: String,
    val tmdbId: Int?,
    val traktId: Int?,
    val tituloJson: String,
    val temporada: Int?,
    val numero: Int?,
    val nombreEpisodio: String?,
    val vistoEn: Long,
)
