package app.balootv.movil.trakt

import app.balootv.movil.dominio.AccionesEpisodio
import app.balootv.movil.dominio.Episodio
import app.balootv.movil.dominio.EpisodioEnCuenta
import app.balootv.movil.dominio.EpisodioTele
import app.balootv.movil.dominio.MarcarEpisodioVisto
import app.balootv.movil.dominio.MarcarEpisodiosVistos
import app.balootv.movil.dominio.MarcasEpisodios
import app.balootv.movil.dominio.QuitarDeSeguirViendo
import app.balootv.movil.dominio.QuitarEpisodiosVistos
import app.balootv.movil.dominio.RecienVistos
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.episodios.RepositorioEpisodios
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.temporal.ChronoUnit
import javax.inject.Inject

/**
 * Lo del menú de un episodio: la marca sale en la ficha al momento ([MarcasEpisodios]) y lo de la cuenta va a la cola, con el número
 * que le da la cuenta (si no se sabe, el de la tele, como el reproductor). Marcar visto el que estaba a medias borra también su
 * pausa; si no, seguiría en «Seguir viendo». Nada se cancela a medias.
 */
class AccionesEpisodioConCola @Inject constructor(
    private val cola: ColaEscrituras,
    private val subida: ProgramadorSubida,
    private val reloj: Reloj,
    private val trakt: RepositorioTrakt,
    private val ideas: RepositorioIdeas,
    private val episodios: RepositorioEpisodios,
    private val marcas: MarcasEpisodios,
    private val recien: RecienVistos,
    private val guardados: VistosGuardados,
) : AccionesEpisodio {

    override suspend fun poner(serie: Titulo, episodios: List<EpisodioTele>, visto: Boolean, sabido: Boolean) = withContext(NonCancellable) {
        val tmdbId = serie.ids.tmdb
        if (tmdbId == null || episodios.isEmpty()) return@withContext
        marcas.poner(serie.clave, episodios.map { it.temporada to it.numero }, visto)
        if (!visto) episodios.forEach { recien.olvidarTerminado(serie.clave, it.temporada, it.numero) }
        val enCuenta = episodios.map { enCuenta(serie, it) }.distinct()
        if (visto) {
            val ahora = reloj.ahora().truncatedTo(ChronoUnit.SECONDS)
            val uno = enCuenta.singleOrNull()
            cola.encolar(if (uno != null) MarcarEpisodioVisto(tmdbId, uno.temporada, uno.episodio, ahora, siFaltaEn = serie.ids.imdb.takeIf { !sabido }) else MarcarEpisodiosVistos(tmdbId, enCuenta, ahora))
            ideas.anotarVisto(serie)
            val enCurso = trakt.inicio().first()?.enCurso.orEmpty().firstOrNull { it.titulo.clave == serie.clave }
            if (enCurso?.episodio?.let { EpisodioEnCuenta(it.temporada, it.numero) in enCuenta } == true) {
                cola.encolar(QuitarDeSeguirViendo(serie.tipo, tmdbId, listOfNotNull(enCurso.playbackId), ocultarSerie = false))
                trakt.quitarDeSeguirViendo(serie.clave)
            }
        } else {
            cola.encolar(QuitarEpisodiosVistos(tmdbId, enCuenta))
            guardados.quitarEpisodios(serie, enCuenta)
        }
        subida.programar()
    }

    private suspend fun enCuenta(serie: Titulo, episodio: EpisodioTele): EpisodioEnCuenta {
        val otro = try {
            episodios.enTrakt(serie, Episodio(episodio.temporada, episodio.numero, episodio.nombre, null))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        return EpisodioEnCuenta(otro?.temporada ?: episodio.temporada, otro?.numero ?: episodio.numero)
    }
}
