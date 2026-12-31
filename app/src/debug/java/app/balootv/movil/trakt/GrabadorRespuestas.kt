package app.balootv.movil.trakt

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/**
 * Solo en la debug (la firmada lleva la versión vacía de `src/release/`): pide a Trakt, con la sesión de este móvil,
 * las respuestas que usan las pruebas y las guarda en `filesDir/pruebas/`, de donde se sacan por adb.
 * El nombre, el usuario, el slug y el uuid de la cuenta se cambian por `usuario`. Los tokens no salen nunca: no están
 * en ninguna de estas respuestas.
 */
class GrabadorRespuestas @Inject constructor(
    @ApplicationContext private val contexto: Context,
    private val api: TraktApi,
) {
    val disponible = true

    /** Graba todas y devuelve cuántas; si una falla, lanza `IOException` con la ruta y el código. */
    suspend fun grabar(): Int = withContext(Dispatchers.IO) {
        val carpeta = File(contexto.filesDir, "pruebas").apply {
            deleteRecursively()
            mkdirs()
        }
        val ajustes = pedir("users/settings")
        val propios = propiosDe(ajustes)
        val hoy = LocalDate.now(ZoneId.of("Europe/Madrid"))
        val rutas = linkedMapOf(
            "users_settings.json" to "users/settings",
            "sync_playback.json" to "sync/playback?extended=full",
            "sync_history.json" to "sync/history?limit=50",
            "sync_watchlist_movies.json" to "sync/watchlist/movies?extended=full",
            "sync_watchlist_shows.json" to "sync/watchlist/shows?extended=full",
            "calendars_my_shows.json" to "calendars/my/shows/$hoy/7",
            "sync_watched_shows.json" to "sync/watched/shows?extended=full",
            // Una serie vista (por su id de Trakt).
            "shows_1390_progress_watched.json" to "shows/1390/progress/watched",
            // Ideas.
            "sync_watched_movies.json" to "sync/watched/movies",
            "recommendations_movies.json" to "recommendations/movies?limit=30&ignore_collected=true&ignore_watchlisted=true",
            "recommendations_shows.json" to "recommendations/shows?limit=30&ignore_collected=true&ignore_watchlisted=true",
            "movies_watched_weekly.json" to "movies/watched/weekly?limit=30",
            "shows_watched_weekly.json" to "shows/watched/weekly?limit=30",
            "movies_watched_monthly.json" to "movies/watched/monthly?limit=30",
            "shows_watched_monthly.json" to "shows/watched/monthly?limit=30",
        )
        val textos = linkedMapOf<String, String>()
        for ((fichero, ruta) in rutas) {
            val texto = if (ruta == "users/settings") ajustes else pedir(ruta)
            textos[fichero] = texto
            File(carpeta, fichero).writeText(anonimizar(texto, propios))
        }
        // «Porque viste»: de lo último visto de cada clase o, si la cuenta no tiene películas vistas, de la primera
        // recomendada o de la más vista de la semana.
        val pelicula = primerId(textos.getValue("sync_watched_movies.json"), "movie")
            ?: primerId(textos.getValue("recommendations_movies.json"), null)
            ?: primerId(textos.getValue("movies_watched_weekly.json"), "movie")
        val serie = primerId(textos.getValue("sync_watched_shows.json"), "show") ?: 1390
        val relacionados = listOfNotNull(
            pelicula?.let { "movies_related.json" to "movies/$it/related?limit=20" },
            "shows_related.json" to "shows/$serie/related?limit=20",
        )
        for ((fichero, ruta) in relacionados) File(carpeta, fichero).writeText(anonimizar(pedir(ruta), propios))
        rutas.size + relacionados.size
    }

    /** El id de Trakt del primer elemento de una lista JSON; `clave` es donde va el título (`movie`, `show`) o null. */
    private fun primerId(json: String, clave: String?): Int? {
        val lista = org.json.JSONArray(json)
        if (lista.length() == 0) return null
        val objeto = lista.getJSONObject(0).let { if (clave == null) it else it.optJSONObject(clave) } ?: return null
        return objeto.optJSONObject("ids")?.optInt("trakt")?.takeIf { it > 0 }
    }

    private suspend fun pedir(ruta: String): String {
        val respuesta = api.crudo(ruta)
        val cuerpo = respuesta.body()
        if (!respuesta.isSuccessful || cuerpo == null) throw IOException("$ruta respondió ${respuesta.code()}")
        return cuerpo.string()
    }

    /**
     * Los valores que identifican la cuenta, de más largo a más corto para que ninguno pise a otro: usuario, nombre,
     * slug, uuid, la dirección del avatar (lleva el hash del correo en gravatar) y el código para compartir.
     */
    private fun propiosDe(ajustes: String): List<String> {
        val raiz = JSONObject(ajustes)
        val usuario = raiz.optJSONObject("user") ?: return emptyList()
        val ids = usuario.optJSONObject("ids")
        val avatar = usuario.optJSONObject("images")?.optJSONObject("avatar")?.optString("full")
        val compartir = raiz.optJSONObject("account")?.optString("share_code")
        return listOf(usuario.optString("username"), usuario.optString("name"), ids?.optString("slug"), ids?.optString("uuid"), avatar, compartir)
            .filterNotNull()
            .filter { it.isNotBlank() }
            .distinct()
            .sortedByDescending { it.length }
    }

    /** Sustituye cada valor propio cuando es una cadena JSON entera (`"nombre"`), no dentro de otros textos. */
    private fun anonimizar(json: String, propios: List<String>): String =
        propios.fold(json) { texto, propio -> texto.replace("\"$propio\"", "\"usuario\"") }
}
