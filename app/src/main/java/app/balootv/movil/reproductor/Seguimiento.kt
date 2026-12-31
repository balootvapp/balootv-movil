package app.balootv.movil.reproductor

/**
 * Lo que el reproductor cuenta de lo que se ve, para el progreso y Trakt: al empezar, al pausar y al terminar o salir.
 * [progreso] en %. La implementación decide qué se sube y cuándo (y la cola si no hay red).
 */
interface Seguimiento {
    /** El punto donde retomar este título o episodio, en % (null si no hay). */
    suspend fun progresoGuardado(p: PeticionReproduccion): Double?
    suspend fun empezar(p: PeticionReproduccion, progreso: Double)
    suspend fun pausar(p: PeticionReproduccion, progreso: Double)
    /** Al salir o al acabar: guarda el punto o, si pasó del umbral, lo marca como visto. */
    suspend fun parar(p: PeticionReproduccion, progreso: Double)
}

/** El episodio que va después de uno, para la cuenta atrás. */
interface BuscadorSiguiente {
    suspend fun despues(p: PeticionReproduccion, e: EpisodioReproducible): EpisodioReproducible?

    /**
     * [p] con el nombre de su episodio y del siguiente como los enseña la ficha, en el idioma de la región: los de Cinemeta y los de
     * la cuenta, que es de donde llegan al pasar de episodio o desde «Seguir viendo», están en inglés. Si no se sabe, como estaban.
     */
    suspend fun conNombres(p: PeticionReproduccion): PeticionReproduccion = p
}
