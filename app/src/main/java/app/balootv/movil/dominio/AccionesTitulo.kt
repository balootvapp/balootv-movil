package app.balootv.movil.dominio

import kotlinx.coroutines.flow.Flow

/** Lo que ofrece la hoja de la pulsación larga sobre un título (y el menú «⋯» de la ficha). */
sealed interface AccionTitulo {
    /** Lo mismo que «Apuntar» sin decir quién (`AnadirPendiente`). */
    data object AnadirAMiLista : AccionTitulo

    /** Lo contrario: fuera de la lista de seguimiento y de «Recomendadas» (`Quitar`). */
    data object QuitarDeMiLista : AccionTitulo

    /** Una película, al historial. */
    data object MarcarVista : AccionTitulo

    /** Una película vista, fuera del historial (`QuitarVisto`). */
    data object MarcarNoVista : AccionTitulo

    /** Todos los episodios vistos de una serie, fuera del historial (`QuitarVisto`). */
    data object MarcarSerieNoVista : AccionTitulo

    /**
     * El episodio de «Seguir viendo» de una serie, al historial. [episodio] va en la numeración de Trakt (la que se
     * escribe); [enTele], si se sabe y es otro, es el que se lee en la hoja.
     */
    data class MarcarEpisodio(val episodio: Episodio, val enTele: Episodio? = null) : AccionTitulo

    /** Todos los episodios emitidos de una serie, al historial. */
    data object MarcarSerie : AccionTitulo

    data object QuitarDeSeguirViendo : AccionTitulo
}

/**
 * Lo que el móvil sabe de un título para decidir la hoja: si está en Mi lista (Trakt o apuntado aquí sin subir), si
 * se sabe que está vista (en una serie, algún episodio), lo que tiene a medias en «Seguir viendo» y si su siguiente
 * episodio está ahí (C8). [sinApuntar]: la cuenta no deja apuntarlo ([NoSeApunta]) y la hoja no lo ofrece.
 */
data class EstadoTitulo(
    val enLista: Boolean, val vista: Boolean, val enCurso: EnCurso?, val conSiguiente: Boolean = false, val sinApuntar: Boolean = false,
)

object OpcionesTitulo {
    /**
     * Cada acción con su contraria, siempre en este orden: añadir a Mi lista o quitar de ella; en una película,
     * marcarla vista o no vista; en una serie, el episodio a medias si lo hay, la serie entera (de una serie nunca se
     * sabe si está terminada) y, si tiene algo visto, desmarcarla; quitar de «Seguir viendo» si está ahí, a medias o
     * con su siguiente episodio (eso no tiene vuelta: Trakt borra el progreso y oculta la serie). Sin id de TMDB, nada:
     * no se puede escribir en Trakt.
     */
    fun para(titulo: Titulo, estado: EstadoTitulo): List<AccionTitulo> = buildList {
        if (titulo.ids.tmdb == null) return@buildList
        if (estado.enLista) add(AccionTitulo.QuitarDeMiLista) else if (!estado.sinApuntar) add(AccionTitulo.AnadirAMiLista)
        if (titulo.tipo == Tipo.PELICULA) {
            add(if (estado.vista) AccionTitulo.MarcarNoVista else AccionTitulo.MarcarVista)
        } else {
            estado.enCurso?.episodio?.let { add(AccionTitulo.MarcarEpisodio(it)) }
            add(AccionTitulo.MarcarSerie)
            if (estado.vista) add(AccionTitulo.MarcarSerieNoVista)
        }
        if (estado.enCurso != null || estado.conSiguiente) add(AccionTitulo.QuitarDeSeguirViendo)
    }
}

/**
 * La hoja de la pulsación larga. Hilt entrega `AccionesTituloConCola`: lee lo guardado en el móvil y, al aplicar,
 * cambia el móvil al momento y deja la escritura en la cola. Sin confirmación: lo hecho se deshace con la acción
 * contraria, que la hoja ofrece al volver a abrirla. La excepción es quitar de lo visto una serie entera, que borra sus
 * fechas en la cuenta: eso lo pregunta la pantalla antes de llamar a [aplicar].
 */
interface AccionesTitulo {
    fun opciones(titulo: Titulo): Flow<List<AccionTitulo>>
    suspend fun aplicar(titulo: Titulo, accion: AccionTitulo)
}
