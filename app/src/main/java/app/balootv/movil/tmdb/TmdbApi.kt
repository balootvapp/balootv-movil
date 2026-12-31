package app.balootv.movil.tmdb

import com.squareup.moshi.Moshi
import app.balootv.cerebro.idioma.RegionContenido
import app.balootv.cerebro.idioma.TmdbDeLaRegion
import app.balootv.movil.tmdb.dto.TmdbBusquedaDto
import app.balootv.movil.tmdb.dto.TmdbColeccionDto
import app.balootv.movil.tmdb.dto.TmdbBusquedaPeliculasDto
import app.balootv.movil.tmdb.dto.TmdbDetalleDto
import app.balootv.movil.tmdb.dto.TmdbFuentesDto
import app.balootv.movil.tmdb.dto.TmdbFindDto
import app.balootv.movil.tmdb.dto.TmdbPalabrasClaveDto
import app.balootv.movil.tmdb.dto.TmdbTemporadaDto
import okhttp3.Cache
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.ResponseBody
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.QueryMap
import retrofit2.http.Tag
import retrofit2.http.Url
import java.util.concurrent.TimeUnit

/**
 * TMDB v3. `language`, `watch_region`, `include_adult` y la clave los pone [ParametrosTmdb] en cada petición. El idioma y el país son
 * los de la `region` con la que va marcada, que en castellano es es-ES y España. Lo que falte en esa región lo completa [TmdbDeLaRegion].
 */
interface TmdbApi {

    /** `tipo` es `Tipo.tmdb` («movie» o «tv»). */
    @GET("{tipo}/{id}")
    suspend fun ficha(
        @Path("tipo") tipo: String,
        @Path("id") id: Int,
        @Query("append_to_response") anexos: String = ANEXOS_FICHA,
        @Tag region: RegionContenido = RegionContenido.CASTELLANO,
    ): TmdbDetalleDto

    /**
     * Las películas y series de una persona (`Reparto.filmografia` de `:cerebro` las elige), solo al abrir su pantalla.
     * El cuerpo tal cual, para que el móvil y Windows lo lean con la misma regla.
     */
    @GET("person/{id}/combined_credits")
    suspend fun filmografia(@Path("id") id: Int, @Tag region: RegionContenido = RegionContenido.CASTELLANO): ResponseBody

    /**
     * La serie para los avisos: lo último emitido y lo próximo. Sin caché (`no-cache` salta la de 6 h de OkHttp): un
     * episodio de ayer tiene que estar.
     */
    @Headers("Cache-Control: no-cache")
    @GET("tv/{id}")
    suspend fun emision(
        @Path("id") id: Int,
        @Query("append_to_response") anexos: String = "watch/providers",
        @Tag region: RegionContenido = RegionContenido.CASTELLANO,
    ): TmdbDetalleDto

    /** Una temporada en la numeración de TMDB; la ficha la casa con la de la tele por número, como la tele. */
    @GET("tv/{id}/season/{temporada}")
    suspend fun temporada(
        @Path("id") id: Int, @Path("temporada") temporada: Int, @Tag region: RegionContenido = RegionContenido.CASTELLANO,
    ): TmdbTemporadaDto

    @GET("find/{imdb}")
    suspend fun porImdb(
        @Path("imdb") imdb: String,
        @Query("external_source") fuente: String = "imdb_id",
        @Tag region: RegionContenido = RegionContenido.CASTELLANO,
    ): TmdbFindDto

    @GET("search/multi")
    suspend fun buscar(@Query("query") texto: String, @Tag region: RegionContenido = RegionContenido.CASTELLANO): TmdbBusquedaDto

    /**
     * Una lista de TMDB de un solo tipo ([ruta] sin la base: `movie/27205/recommendations`, `trending/tv/week`,
     * `discover/tv`…), para las ideas del Inicio sin Trakt.
     */
    @GET
    suspend fun lista(
        @Url ruta: String, @QueryMap parametros: Map<String, String> = emptyMap(), @Tag region: RegionContenido = RegionContenido.CASTELLANO,
    ): TmdbBusquedaDto

    /**
     * Lo que el motor de fuentes necesita de la ficha: el título en inglés (el de TMDB, sin traducir) y, en las películas,
     * las fechas de estreno de todos los países; en todo, el título de México (traducciones). El `language` explícito manda sobre el de [ParametrosTmdb].
     */
    @GET("{tipo}/{id}")
    suspend fun fichaParaFuentes(
        @Path("tipo") tipo: String,
        @Path("id") id: Int,
        @Query("language") idioma: String = "en-US",
        @Query("append_to_response") anexos: String? = null,
    ): TmdbFuentesDto

    @GET("search/movie")
    suspend fun buscarPeliculas(@Query("query") texto: String, @Query("language") idioma: String): TmdbBusquedaPeliculasDto

    @GET("collection/{id}")
    suspend fun coleccion(@Path("id") id: Int, @Tag region: RegionContenido = RegionContenido.CASTELLANO): TmdbColeccionDto

    @GET("movie/{id}/keywords")
    suspend fun palabrasClave(@Path("id") id: Int): TmdbPalabrasClaveDto
}

/** Lo que acompaña siempre a la ficha; la ficha de la app añade los créditos de su tipo (`Reparto.anexo`). */
const val ANEXOS_FICHA = "external_ids,watch/providers"

/** Los parámetros fijos de la app: el idioma y el país de la región de la petición (sin ella, España) y sin contenido adulto. */
class ParametrosTmdb(private val apiKey: String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val region = chain.request().tag(RegionContenido::class.java) ?: RegionContenido.CASTELLANO
        val url = chain.request().url.newBuilder()
            .setQueryParameter("api_key", apiKey)
            // Salvo que la petición pida otro idioma (el título en inglés de las fuentes).
            .apply { if (chain.request().url.queryParameter("language") == null) setQueryParameter("language", region.idiomaTmdb) }
            .setQueryParameter("watch_region", region.pais)
            .setQueryParameter("include_adult", "false")
            .build()
        return chain.proceed(chain.request().newBuilder().url(url).build())
    }
}

/** Monta el cliente de TMDB, para Hilt y para las pruebas (con MockWebServer y sin caché). */
object Tmdb {
    const val BASE = "https://api.themoviedb.org/3/"
    private const val HORAS_CACHE = 6

    val moshi: Moshi = Moshi.Builder().build()

    /**
     * Con [cache], las respuestas buenas se guardan 6 h aunque TMDB diga otra cosa, como hace la tele
     * (`ClienteTmdbCatalogo.deLaApp`): volver a abrir la app el mismo día no repite consultas.
     */
    fun cliente(apiKey: String, cache: Cache? = null): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(ParametrosTmdb(apiKey))
            .addInterceptor(TmdbDeLaRegion())
            .apply {
                if (cache != null) {
                    cache(cache)
                    addNetworkInterceptor { cadena ->
                        val respuesta = cadena.proceed(cadena.request())
                        if (!respuesta.isSuccessful) return@addNetworkInterceptor respuesta
                        respuesta.newBuilder()
                            .removeHeader("Pragma")
                            .header("Cache-Control", "public, max-age=${HORAS_CACHE * 3600}")
                            .build()
                    }
                }
            }
            .callTimeout(10, TimeUnit.SECONDS)
            .build()

    fun retrofit(base: HttpUrl, cliente: OkHttpClient): Retrofit =
        Retrofit.Builder()
            .baseUrl(base)
            .client(cliente)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
}
