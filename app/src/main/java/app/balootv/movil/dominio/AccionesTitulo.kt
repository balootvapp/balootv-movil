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

    /** El primer episodio sin ver de una serie que no está a medias, como lo numera la tele. [serie] lleva su número de IMDb. */
    data class MarcarQueToca(val serie: Titulo, val episodio: EpisodioTele) : AccionTitulo

    /** Todos los episodios emitidos de una serie, al historial. */
    data object MarcarSerie : AccionTitulo

    data object QuitarDeSeguirViendo : AccionTitulo

    /** Que una serie no salga en los estrenos de Inicio. Lo visto, Mi lista y «Seguir viendo» no cambian. */
    data object DejarDeSeguir : AccionTitulo

    data object VolverASeguir : AccionTitulo
}

/**
 * Lo que el móvil sabe de un título para decidir la hoja: si está en Mi lista (Trakt o apuntado aquí sin subir), si
 * se sabe que está vista (en una serie, algún episodio), lo que tiene a medias en «Seguir viendo» y si su siguiente
 * episodio está ahí (C8). [sinApuntar]: la cuenta no deja apuntarlo ([NoSeApunta]) y la hoja no lo ofrece.
 * [enEstrenos]: la hoja se abrió en una de las dos filas con los estrenos de las series que se siguen; [noSigue]: es una
 * serie que se ha dejado de seguir.
 */
data class EstadoTitulo(
    val enLista: Boolean, val vista: Boolean, val enCurso: EnCurso?, val conSiguiente: Boolean = false, val sinApuntar: Boolean = false,
    val enEstrenos: Boolean = false, val noSigue: Boolean = false,
)

object OpcionesTitulo {
    /**
     * Las [opciones] con el episodio que [toca], que se sabe un momento después de abrir la hoja. Va el primero porque la hoja crece
     * hacia arriba y así los demás botones no se mueven. Si ya está el de «Seguir viendo», ese es el que toca.
     */
    fun conElQueToca(opciones: List<AccionTitulo>, toca: AccionTitulo.MarcarQueToca?): List<AccionTitulo> =
        if (toca == null || opciones.isEmpty() || opciones.any { it is AccionTitulo.MarcarEpisodio }) opciones else listOf(toca) + opciones

    /**
     * Cada acción con su contraria, siempre en este orden: añadir a Mi lista o quitar de ella; en una película,
     * marcarla vista o no vista; en una serie, el episodio a medias si lo hay, la serie entera (de una serie nunca se
     * sabe si está terminada) y, si tiene algo visto, desmarcarla; quitar de «Seguir viendo» si está ahí, a medias o
     * con su siguiente episodio (eso no tiene vuelta: Trakt borra el progreso y oculta la serie). La última, dejar de seguir
     * la serie (solo en sus estrenos) o, en cualquier sitio, volver a seguirla. Sin id de TMDB, nada: no se puede escribir en
     * Trakt.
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
        if (titulo.tipo == Tipo.SERIE) {
            if (estado.noSigue) add(AccionTitulo.VolverASeguir) else if (estado.enEstrenos) add(AccionTitulo.DejarDeSeguir)
        }
    }
}

/**
 * La hoja de la pulsación larga. Hilt entrega `AccionesTituloConCola`: lee lo guardado en el móvil y, al aplicar,
 * cambia el móvil al momento y deja la escritura en la cola. Sin confirmación: lo hecho se deshace con la acción
 * contraria, que la hoja ofrece al volver a abrirla. La excepción es quitar de lo visto una serie entera, que borra sus
 * fechas en la cuenta: eso lo pregunta la pantalla antes de llamar a [aplicar].
 */
interface AccionesTitulo {
    /** [enEstrenos]: se abre en una fila de estrenos de las series que se siguen. */
    fun opciones(titulo: Titulo, enEstrenos: Boolean = false): Flow<List<AccionTitulo>>
    suspend fun aplicar(titulo: Titulo, accion: AccionTitulo)

    /** Deja de seguir la serie o vuelve a seguirla; false si no se ha podido guardar. */
    suspend fun seguir(titulo: Titulo, seguir: Boolean): Boolean = false
}
