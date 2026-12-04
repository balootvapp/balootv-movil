package app.balootv.movil.reproductor

import android.app.ActivityOptions
import android.content.Context
import app.balootv.movil.R
import app.balootv.movil.dominio.EpisodioTele
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo

/** Cómo una pantalla pide reproducir un título: arma la [PeticionReproduccion] y abre el reproductor. */
object Reproducir {

    private val JAPONES = Regex("[\\p{IsHiragana}\\p{IsKatakana}]")

    /**
     * La petición de [titulo] (y, de una serie, del [episodio], en la numeración de la tele). Null sin IMDb: los addons
     * buscan por él. Anime: animación con el título original en japonés (la tele mira el idioma original de TMDB, que
     * el móvil no guarda).
     */
    fun peticion(titulo: Titulo, episodio: EpisodioTele? = null, posicionMs: Long? = null): PeticionReproduccion? {
        val imdb = titulo.ids.imdb?.takeIf { it.startsWith("tt") } ?: return null
        val tmdb = titulo.ids.tmdb ?: return null
        val serie = titulo.tipo == Tipo.SERIE
        if (serie && episodio == null) return null
        return PeticionReproduccion(
            tmdbId = tmdb,
            imdb = imdb,
            serie = serie,
            titulo = titulo.titulo,
            tituloEs = titulo.titulo,
            tituloOriginal = titulo.tituloOriginal,
            anio = titulo.anio,
            duracionMin = episodio?.duracionMin ?: titulo.duracionMin.takeIf { !serie },
            anime = titulo.generos.orEmpty().any { it.equals("Animación", true) } &&
                titulo.tituloOriginal?.let(JAPONES::containsMatchIn) == true,
            episodio = episodio?.let { EpisodioReproducible(it.temporada, it.numero, it.nombre) },
            fondo = titulo.fondo ?: titulo.cartel,
            posicionMs = posicionMs,
        )
    }

    /** Con un fundido corto (`anim/entrar_reproductor`), no el deslizamiento del sistema. */
    fun abrir(contexto: Context, p: PeticionReproduccion) {
        val entrada = ActivityOptions.makeCustomAnimation(contexto, R.anim.entrar_reproductor, R.anim.quedarse)
        contexto.startActivity(p.intent(contexto), entrada.toBundle())
    }
}
