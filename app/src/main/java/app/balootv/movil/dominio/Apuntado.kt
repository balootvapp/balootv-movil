package app.balootv.movil.dominio

import java.time.Instant

enum class EstadoApuntado { PENDIENTE, VISTA, QUITADA }

/**
 * Un título apuntado en Mi lista desde el móvil. Se guarda aquí para enseñarlo al momento, sin esperar a que suba a la
 * lista de seguimiento de Trakt. Solo títulos con id de TMDB: se apuntan desde una búsqueda o una ficha de TMDB.
 */
data class Apuntado(
    val id: Long,
    val tipo: Tipo,
    val tmdbId: Int,
    val titulo: String,
    val fecha: Instant,
    val estado: EstadoApuntado,
) {
    /** La misma que `Titulo.clave`, para unir con lo que llega de Trakt. */
    val clave: String get() = "${tipo.name}:${Ids(tmdbId).clave}"
}

/**
 * Si lo apuntado sale en Mi lista aunque la lista de seguimiento guardada de Trakt no lo traiga: mientras espera en la
 * cola ([sinSubir]) o si se apuntó después de la última lectura de las listas ([listas]). Lo que una lectura posterior
 * ya no trae (visto en la tele, quitado en trakt.tv) deja de salir.
 */
fun Apuntado.aunNoLeida(listas: Guardado?, sinSubir: Boolean): Boolean =
    sinSubir || listas == null || fecha.isAfter(listas.actualizadoEn)

