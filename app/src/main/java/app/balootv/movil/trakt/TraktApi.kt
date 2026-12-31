package app.balootv.movil.trakt

import app.balootv.movil.trakt.dto.TraktOcultarDto
import com.squareup.moshi.Moshi
import app.balootv.movil.trakt.dto.TraktCalendarShowDto
import app.balootv.movil.trakt.dto.TraktDeviceCodeRequestDto
import app.balootv.movil.trakt.dto.TraktDeviceCodeResponseDto
import app.balootv.movil.trakt.dto.TraktDeviceTokenRequestDto
import app.balootv.movil.trakt.dto.TraktHiddenItemDto
import app.balootv.movil.trakt.dto.TraktHistoryItemDto
import app.balootv.movil.trakt.dto.TraktHistoryRemoveDto
import app.balootv.movil.trakt.dto.TraktListItemDto
import app.balootv.movil.trakt.dto.TraktMostWatchedDto
import app.balootv.movil.trakt.dto.TraktMovieDto
import app.balootv.movil.trakt.dto.TraktPlaybackItemDto
import app.balootv.movil.trakt.dto.TraktRefreshTokenRequestDto
import app.balootv.movil.trakt.dto.TraktScrobbleDto
import app.balootv.movil.trakt.dto.TraktSeasonDto
import app.balootv.movil.trakt.dto.TraktShowDto
import app.balootv.movil.trakt.dto.TraktShowProgressDto
import app.balootv.movil.trakt.dto.TraktSyncItemsDto
import app.balootv.movil.trakt.dto.TraktSyncResponseDto
import app.balootv.movil.trakt.dto.TraktTokenResponseDto
import app.balootv.movil.trakt.dto.TraktUserListDto
import app.balootv.movil.trakt.dto.TraktUserSettingsResponseDto
import app.balootv.movil.trakt.dto.TraktWatchedMovieDto
import app.balootv.movil.trakt.dto.TraktWatchedShowDto
import app.balootv.movil.trakt.dto.TraktWatchedShowProgresoDto
import app.balootv.movil.trakt.dto.TraktUltimasActividadesDto
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url

/**
 * Autenticación de Trakt. Vive en un OkHttp **sin** autenticador: renovar el token no puede volver a pasar por la
 * renovación.
 */
interface TraktOauthApi {
    @POST("oauth/device/code")
    suspend fun pedirCodigo(@Body cuerpo: TraktDeviceCodeRequestDto): Response<TraktDeviceCodeResponseDto>

    @POST("oauth/device/token")
    suspend fun pedirToken(@Body cuerpo: TraktDeviceTokenRequestDto): Response<TraktTokenResponseDto>

    /** Síncrona: la llama `AutenticadorTrakt` desde un hilo de OkHttp. */
    @POST("oauth/token")
    fun renovar(@Body cuerpo: TraktRefreshTokenRequestDto): Call<TraktTokenResponseDto>

    /** Los ajustes del usuario con un token recién dado, antes de que haya sesión guardada. */
    @GET("users/settings")
    suspend fun ajustesUsuario(@Header("Authorization") autorizacion: String): Response<TraktUserSettingsResponseDto>
}

/** La API con sesión: el OkHttp que la sirve pone el token y lo renueva (`AutenticadorTrakt`). */
interface TraktApi {
    @GET("users/settings")
    suspend fun ajustesUsuario(): Response<TraktUserSettingsResponseDto>

    @GET("sync/playback")
    suspend fun getPlayback(@Query("extended") extended: String = "full"): Response<List<TraktPlaybackItemDto>>

    @GET("sync/history")
    suspend fun getHistory(@Query("limit") limit: Int = 50): Response<List<TraktHistoryItemDto>>

    /**
     * Una página del historial completo (`RepositorioHistorial`); `startAt` (ISO, incluido) para pedir solo lo nuevo.
     * Cuántas páginas hay va en la cabecera `X-Pagination-Page-Count`.
     */
    @GET("sync/history")
    suspend fun getHistorial(
        @Query("page") pagina: Int,
        @Query("limit") limite: Int = 100,
        @Query("start_at") desde: String? = null,
    ): Response<List<TraktHistoryItemDto>>

    /**
     * Todas las series vistas, con el `status` de cada una (`extended=full`) y sin temporadas: desde julio de 2026 Trakt
     * solo las manda con `extended=progress` (100 por página), que es como lo pide la tele.
     */
    @GET("sync/watched/shows")
    suspend fun getWatchedShows(@Query("extended") extended: String = "full"): Response<List<TraktWatchedShowDto>>

    /**
     * Las series vistas con lo emitido de cada una y lo visto por temporadas (la marca de «visto»), a
     * páginas: cuántas hay va en `X-Pagination-Page-Count`.
     */
    @GET("sync/watched/shows")
    suspend fun getSeriesVistasConProgreso(
        @Query("page") pagina: Int,
        @Query("limit") limite: Int = 100,
        @Query("extended") extended: String = "full,progress",
    ): Response<List<TraktWatchedShowProgresoDto>>

    /** Cuándo cambió por última vez cada cosa de la cuenta: si lo visto no cambió, no se vuelve a bajar. */
    @GET("sync/last_activities")
    suspend fun getUltimasActividades(): Response<TraktUltimasActividadesDto>

    /** Lo visto de una serie por temporadas; `id` es el de Trakt. */
    @GET("shows/{id}/progress/watched")
    suspend fun getShowProgress(@Path("id") id: Int): Response<TraktShowProgressDto>

    /**
     * Lo mismo con el id de IMDb, que es el que tiene la ficha; trae lo visto de cada episodio. Con los especiales, que Trakt no da si no
     * se piden: sin ellos, uno ya visto se apuntaría otra vez.
     */
    @GET("shows/{id}/progress/watched")
    suspend fun getShowProgressImdb(@Path("id") imdb: String, @Query("specials") especiales: Boolean = true): Response<TraktShowProgressDto>

    /** Las temporadas con sus episodios; `id` vale el de IMDb. Pública: no hace falta sesión. */
    @GET("shows/{id}/seasons")
    suspend fun getShowSeasons(
        @Path("id") id: String,
        @Query("extended") extended: String = "episodes",
    ): Response<List<TraktSeasonDto>>

    /** `type`: `movies` o `shows`. Los ítems tienen la forma de los de una lista, como en la tele. */
    @GET("sync/watchlist/{type}")
    suspend fun getWatchlist(
        @Path("type") type: String,
        @Query("extended") extended: String = "full",
    ): Response<List<TraktListItemDto>>

    /** Las listas propias del usuario (no la de seguimiento): solo se leen. */
    @GET("users/me/lists")
    suspend fun getMisListas(): Response<List<TraktUserListDto>>

    /** Las películas y series de una lista propia, en su orden; `id` es el de Trakt de la lista. */
    @GET("users/me/lists/{id}/items/movie,show")
    suspend fun getElementosLista(
        @Path("id") id: Long,
        @Query("extended") extended: String = "full",
    ): Response<List<TraktListItemDto>>

    /** `startDate` en `aaaa-mm-dd`; Trakt cuenta los días en UTC. */
    @GET("calendars/my/shows/{startDate}/{days}")
    suspend fun getMyCalendarShows(
        @Path("startDate") startDate: String,
        @Path("days") days: Int,
    ): Response<List<TraktCalendarShowDto>>

    // Ideas: diez GET por refresco, como mucho una vez al día.

    @GET("sync/watched/movies")
    suspend fun getWatchedMovies(): Response<List<TraktWatchedMovieDto>>

    @GET("recommendations/movies")
    suspend fun getRecommendedMovies(
        @Query("limit") limit: Int = 30,
        @Query("ignore_collected") ignoreCollected: Boolean = true,
        @Query("ignore_watchlisted") ignoreWatchlisted: Boolean = true,
    ): Response<List<TraktMovieDto>>

    @GET("recommendations/shows")
    suspend fun getRecommendedShows(
        @Query("limit") limit: Int = 30,
        @Query("ignore_collected") ignoreCollected: Boolean = true,
        @Query("ignore_watchlisted") ignoreWatchlisted: Boolean = true,
    ): Response<List<TraktShowDto>>

    /** `id` es el de Trakt. */
    @GET("movies/{id}/related")
    suspend fun getRelatedMovies(@Path("id") id: Int, @Query("limit") limit: Int = 20): Response<List<TraktMovieDto>>

    @GET("shows/{id}/related")
    suspend fun getRelatedShows(@Path("id") id: Int, @Query("limit") limit: Int = 20): Response<List<TraktShowDto>>

    /** `type`: `movies` o `shows`; `period`: `weekly` o `monthly`. */
    @GET("{type}/watched/{period}")
    suspend fun getMostWatched(
        @Path("type") type: String,
        @Path("period") period: String,
        @Query("limit") limit: Int = 30,
    ): Response<List<TraktMostWatchedDto>>

    // Escrituras: solo las hace `ColaEscrituras` (y `removeHistory`, `DeshacerVisto` de la debug), a un POST por
    // segundo como mucho (`RitmoEscrituras`). Añadir responde 201.

    @POST("sync/watchlist")
    suspend fun addToWatchlist(@Body cuerpo: TraktSyncItemsDto): Response<TraktSyncResponseDto>

    @POST("sync/watchlist/remove")
    suspend fun removeFromWatchlist(@Body cuerpo: TraktSyncItemsDto): Response<TraktSyncResponseDto>

    @POST("sync/history")
    suspend fun addHistory(@Body cuerpo: TraktSyncItemsDto): Response<TraktSyncResponseDto>

    /** Quita una entrada de «Seguir viendo»: 204, o 404 si ya no existe. */
    /** [accion]: `start`, `pause` o `stop`. 409: ya se apuntó hace poco (Trakt lo da por bueno). */
    @POST("scrobble/{accion}")
    suspend fun scrobble(@Path("accion") accion: String, @Body cuerpo: TraktScrobbleDto): Response<ResponseBody>

    @DELETE("sync/playback/{id}")
    suspend fun removePlayback(@Path("id") id: Long): Response<Unit>

    /**
     * Una página de las series ocultas de una sección (`progress_watched` o `dropped`), que la tele quita de «Seguir
     * viendo». Cuántas páginas hay va en la cabecera `X-Pagination-Page-Count`.
     */
    @GET("users/hidden/{seccion}")
    suspend fun getOcultas(
        @Path("seccion") seccion: String,
        @Query("page") pagina: Int,
        @Query("type") tipo: String = "show",
        @Query("limit") limite: Int = 100,
    ): Response<List<TraktHiddenItemDto>>

    /** Quita series de las ocultas de una [seccion] de `users/hidden` (`progress_watched`, `dropped`): responde 200. */
    @POST("users/hidden/{seccion}/remove")
    suspend fun mostrar(@Path("seccion") seccion: String, @Body cuerpo: TraktSyncItemsDto): Response<TraktSyncResponseDto>

    /** Quita series del calendario de Trakt («Dejar de seguir»), sin tocar lo visto ni «Seguir viendo». */
    @POST("users/hidden/calendar")
    suspend fun quitarDelCalendario(@Body cuerpo: TraktSyncItemsDto): Response<TraktOcultarDto>

    /** Las devuelve al calendario («Volver a seguir»). */
    @POST("users/hidden/calendar/remove")
    suspend fun devolverAlCalendario(@Body cuerpo: TraktSyncItemsDto): Response<TraktOcultarDto>

    /** Oculta una serie del progreso de Trakt (y, por tanto, de «Seguir viendo» en la tele). */
    @POST("users/hidden/progress_watched")
    suspend fun hideProgress(@Body cuerpo: TraktSyncItemsDto): Response<TraktSyncResponseDto>

    /** Lo mismo que `addHistory`, al revés: responde 200 con lo borrado en `deleted`. */
    @POST("sync/history/remove")
    suspend fun removeFromHistory(@Body cuerpo: TraktSyncItemsDto): Response<TraktSyncResponseDto>

    @POST("sync/history/remove")
    suspend fun removeHistory(@Body cuerpo: TraktHistoryRemoveDto): Response<TraktSyncResponseDto>

    /** Una respuesta tal cual, para `GrabadorRespuestas` (solo debug). */
    @GET
    suspend fun crudo(@Url ruta: String): Response<ResponseBody>
}

/** Cómo se montan los dos clientes de Trakt; lo usan el módulo de Hilt y las pruebas. */
object Trakt {
    const val BASE = "https://api.trakt.tv/"

    val moshi: Moshi = Moshi.Builder().build()

    fun clienteOauth(clientId: String): OkHttpClient =
        OkHttpClient.Builder().addInterceptor(CabecerasTrakt(clientId)).build()

    fun clienteApi(clientId: String, autenticador: AutenticadorTrakt): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(CabecerasTrakt(clientId))
            .addInterceptor(autenticador.interceptor)
            .authenticator(autenticador)
            // De red, no de aplicación: también cuenta el POST que se repite tras renovar el token.
            .addNetworkInterceptor(RitmoEscrituras())
            .build()

    fun retrofit(base: HttpUrl, cliente: OkHttpClient): Retrofit =
        Retrofit.Builder()
            .baseUrl(base)
            .client(cliente)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
}

/** Las secciones de `users/hidden` que la tele lee para Seguir viendo (`dropped` viene de Nuvio). */
val SECCIONES_OCULTAS = listOf("progress_watched", "dropped")
