package app.balootv.movil.dominio

/** Marcar o desmarcar episodios desde su menú, en la ficha de la serie. Hilt entrega `AccionesEpisodioConCola`. */
fun interface AccionesEpisodio {
    /**
     * Deja [episodios] de [serie] (como los numera la tele) vistos o no vistos: primero aquí y después, en la cola de la cuenta.
     * [sabido]: la cuenta ya había dicho lo visto. Si no, uno marcado puede constar en ella y se mira antes de subirlo.
     */
    suspend fun poner(serie: Titulo, episodios: List<EpisodioTele>, visto: Boolean, sabido: Boolean)
}
