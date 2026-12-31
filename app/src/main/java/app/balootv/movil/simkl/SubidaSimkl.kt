package app.balootv.movil.simkl

import app.balootv.cerebro.simkl.ClienteSimkl
import app.balootv.cerebro.simkl.EpisodioSimkl
import app.balootv.cerebro.simkl.MedioSimkl
import app.balootv.cerebro.simkl.TituloSimkl
import app.balootv.movil.dominio.AnadirPendiente
import app.balootv.movil.dominio.DevolverSerie
import app.balootv.movil.dominio.MarcarEpisodioVisto
import app.balootv.movil.dominio.MarcarEpisodiosVistos
import app.balootv.movil.dominio.QuitarEpisodiosVistos
import app.balootv.movil.dominio.MarcarSerieVista
import app.balootv.movil.dominio.MarcarVisto
import app.balootv.movil.dominio.Operacion
import app.balootv.movil.dominio.Quitar
import app.balootv.movil.dominio.QuitarDeSeguirViendo
import app.balootv.movil.dominio.QuitarDelHistorial
import app.balootv.movil.dominio.QuitarVisto
import app.balootv.movil.dominio.Tipo

/**
 * Cómo sube a SIMKL cada operación de la cola (la misma cola y la misma tarea que Trakt). Lo que falla sale como
 * `FalloSimkl`, que la cola traduce a sus desenlaces.
 *
 * - Mi lista es «Plan to watch»: apuntar es `add-to-list`; quitar, `ClienteSimkl.quitarDePendientes`, que solo toca
 *   lo que está en «Plan to watch» y no borra nada visto (lo pasa a «viendo» o «vista»). Si SIMKL no apunta el título
 *   porque ya está visto o empezado, se avisa con [alNoApuntar] para deshacer lo apuntado en el móvil: si no, quedaba
 *   como apuntado sin estarlo.
 * - Lo visto va al historial (SIMKL ignora lo repetido, así que el respaldo no necesita mirar antes); quitarlo saca
 *   el título de la biblioteca, salvo que allí solo esté en «Plan to watch».
 * - «Quitar de Seguir viendo» borra cada pausa; SIMKL no oculta series, así que esa parte no hace nada. Quitar del
 *   historial una entrada suelta y devolver una serie oculta son de Trakt: no hacen nada.
 */
class SubidaSimkl(
    private val cliente: ClienteSimkl,
    private val alNoApuntar: suspend (tipo: Tipo, tmdbId: Int) -> Unit = { _, _ -> },
) {

    suspend fun subir(operacion: Operacion, guardar: suspend (Operacion) -> Unit) {
        val titulo = titulo(operacion)
        when (operacion) {
            is AnadirPendiente -> if (!cliente.anadirAPendientes(titulo)) alNoApuntar(operacion.tipo, operacion.tmdbId)
            is Quitar -> cliente.quitarDePendientes(titulo)
            is MarcarVisto ->
                if (operacion.tipo == Tipo.PELICULA) cliente.marcarPeliculaVista(titulo, operacion.vistoEn)
                else cliente.marcarSerieVista(titulo, operacion.vistoEn)
            is MarcarSerieVista -> cliente.marcarSerieVista(titulo, operacion.vistoEn)
            is MarcarEpisodioVisto ->
                cliente.marcarEpisodioVisto(titulo, EpisodioSimkl(operacion.temporada, operacion.episodio), operacion.vistoEn)
            is MarcarEpisodiosVistos ->
                cliente.marcarEpisodiosVistos(titulo, operacion.episodios.map { EpisodioSimkl(it.temporada, it.episodio) }, operacion.vistoEn)
            is QuitarEpisodiosVistos ->
                cliente.quitarEpisodiosVistos(titulo, operacion.episodios.map { EpisodioSimkl(it.temporada, it.episodio) })
            is QuitarVisto -> cliente.quitarLoVisto(titulo)
            is QuitarDeSeguirViendo -> {
                var resto: QuitarDeSeguirViendo = operacion
                if (operacion.hasta != null) {
                    // Las pausas de ese título de hasta que se quitó, aunque la tarjeta no las trajera.
                    val buscada = operacion.copy(playbackIds = emptyList())
                    val enSimkl = cliente.pausados()
                        .filter { it.titulo.medio == titulo.medio && it.titulo.tmdb == operacion.tmdbId && buscada.cubre(it.id, it.pausadoEn) }
                        .map { it.id }
                    if (enSimkl.any { it !in resto.playbackIds }) {
                        resto = resto.copy(playbackIds = (resto.playbackIds + enSimkl).distinct())
                        guardar(resto)
                    }
                }
                for (id in resto.playbackIds.toList()) {
                    cliente.borrarPausado(id)
                    resto = resto.copy(playbackIds = resto.playbackIds - id)
                    guardar(resto)
                }
            }
            is QuitarDelHistorial, is DevolverSerie -> Unit
        }
    }

    private fun titulo(operacion: Operacion) = TituloSimkl(
        medio = if (operacion.tipo == Tipo.PELICULA) MedioSimkl.PELICULA else MedioSimkl.SERIE,
        tmdb = operacion.tmdbId,
        imdb = null,
        titulo = null,
        anio = null,
    )
}
