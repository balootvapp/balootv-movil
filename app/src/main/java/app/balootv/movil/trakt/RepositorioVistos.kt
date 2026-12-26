package app.balootv.movil.trakt

import app.balootv.cerebro.simkl.ActividadesSimkl
import app.balootv.cerebro.simkl.ClienteSimkl
import app.balootv.cerebro.simkl.FalloSimkl
import app.balootv.movil.datos.InicioCacheDao
import app.balootv.movil.datos.entidades.InicioCacheEntidad
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.dominio.Servicio
import app.balootv.movil.dominio.SinConexion
import app.balootv.movil.dominio.Vistos
import app.balootv.movil.dominio.VistosDeCuenta
import app.balootv.movil.dominio.vistoEnteroEnCola
import app.balootv.movil.simkl.RepositorioSimkl
import app.balootv.movil.trakt.dto.TraktShowDto
import app.balootv.movil.trakt.dto.TraktUltimasActividadesDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException
import java.time.Duration
import javax.inject.Inject

/**
 * Lo visto de la cuenta para la marca de los carteles: las películas vistas y las series vistas enteras.
 *
 * Como el resto: [claves] lee lo guardado y la cola, y nada más; [refrescar] pregunta antes a la cuenta si lo visto ha
 * cambiado (una petición) y solo entonces lo baja entero. Con Trakt, `sync/watched/movies` y `sync/watched/shows` con lo
 * emitido de cada serie; con SIMKL, lo «Completed» de películas, series y anime. Una vez al día se baja aunque no haya
 * cambios: una serie con un episodio nuevo deja de estar vista sin que la cuenta cambie.
 */
class RepositorioVistos @Inject constructor(
    private val api: TraktApi,
    private val simkl: ClienteSimkl,
    private val dao: InicioCacheDao,
    private val cola: ColaEscrituras,
    private val cuenta: EstadoCuenta,
    private val reloj: Reloj,
) {

    /** Las `Titulo.clave` vistas, con lo marcado en el móvil que aún espera en la cola. Sin cuenta, ninguna. */
    val claves: Flow<Set<String>> = combine(
        combine(cuenta.servicio, cuenta.caducada) { servicio, caducada -> servicio != null && !caducada },
        dao.leer(CLAVE).map { it?.let { e -> leer(e.json) }?.claves.orEmpty() },
        cola.operacionesPorSubir(),
    ) { conCuenta, deCuenta, operaciones -> Vistos.claves(conCuenta, deCuenta, operaciones) }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    /**
     * Lo marcado visto entero (true) o desmarcado (false) en el móvil que aún espera en la cola, por `Titulo.clave`.
     * Sin cuenta, nada: tampoco hay marca de visto. Con ello el catálogo quita o devuelve un cartel sin cargar de nuevo.
     */
    val recienMarcadas: Flow<Map<String, Boolean>> = combine(
        combine(cuenta.servicio, cuenta.caducada) { servicio, caducada -> servicio != null && !caducada },
        cola.operacionesPorSubir(),
    ) { conCuenta, operaciones -> if (conCuenta) vistoEnteroEnCola(operaciones) else emptyMap() }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    /** Sin red lanza [SinConexion] y lo guardado se queda; sin cuenta no hace nada. */
    suspend fun refrescar() {
        val servicio = cuenta.servicio.first() ?: return
        val guardado = dao.leer(CLAVE).first()
        val anterior = guardado?.let { leer(it.json) }
        val reciente = guardado != null && Duration.between(java.time.Instant.ofEpochMilli(guardado.guardadoEn), reloj.ahora()) < UN_DIA
        try {
            val nuevos = when (servicio) {
                Servicio.TRAKT -> deTrakt(anterior?.marca?.takeIf { reciente })
                Servicio.SIMKL -> deSimkl(anterior?.marca?.takeIf { reciente })
            } ?: return
            dao.guardar(InicioCacheEntidad(CLAVE, json.encodeToString(VistosDeCuenta.serializer(), nuevos), reloj.ahora().toEpochMilli(), sinConexion = false))
        } catch (e: IOException) {
            throw SinConexion(e)
        } catch (e: FalloSimkl) {
            if (e is FalloSimkl.SinRed || e is FalloSimkl.Caido || e is FalloSimkl.Ritmo) throw SinConexion(e)
            throw e
        }
    }

    /** null si lo visto no ha cambiado desde [marcaAnterior]. */
    private suspend fun deTrakt(marcaAnterior: String?): VistosDeCuenta? {
        val marca = marcaTrakt(api.getUltimasActividades().cuerpo())
        if (marca == marcaAnterior) return null
        val peliculas = api.getWatchedMovies().cuerpo().mapNotNull { tituloMinimo(it.movie, null)?.clave }
        val series = buildList {
            var pagina = 1
            do {
                val respuesta = api.getSeriesVistasConProgreso(pagina)
                addAll(respuesta.cuerpo())
                val paginas = respuesta.headers()["X-Pagination-Page-Count"]?.toIntOrNull() ?: 1
                pagina++
            } while (pagina <= paginas && pagina <= MAX_PAGINAS)
        }.mapNotNull { vista ->
            val show = vista.show ?: return@mapNotNull null
            val episodios = vista.seasons.orEmpty().flatMap { t -> t.episodes.orEmpty().mapNotNull { e -> (t.number ?: return@mapNotNull null) to (e.number ?: return@mapNotNull null) } }
            if (!Vistos.serieEntera(show.airedEpisodes, episodios)) return@mapNotNull null
            tituloMinimo(null, TraktShowDto(title = show.title ?: "", year = show.year, ids = show.ids))?.clave
        }
        return VistosDeCuenta((peliculas + series).toSet(), marca)
    }

    /** null si lo «Completed» no ha cambiado desde [marcaAnterior]. */
    private suspend fun deSimkl(marcaAnterior: String?): VistosDeCuenta? {
        val actividades = simkl.actividades()
        val anteriores = marcaAnterior?.removePrefix(SIMKL)?.takeIf { marcaAnterior.startsWith(SIMKL) }?.let(ActividadesSimkl::desde)
        if (anteriores != null && !RepositorioSimkl.cambio(actividades, anteriores, CAMPOS_SIMKL)) return null
        val claves = TIPOS_SIMKL.flatMap { simkl.completados(it) }.mapNotNull { RepositorioSimkl.minimo(it.titulo)?.clave }.toSet()
        return VistosDeCuenta(claves, SIMKL + actividades.aTexto())
    }

    private fun leer(texto: String): VistosDeCuenta? =
        try {
            json.decodeFromString(VistosDeCuenta.serializer(), texto)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    companion object {
        const val CLAVE = "vistos"
        private const val SIMKL = "simkl:"
        private const val MAX_PAGINAS = 50
        private val UN_DIA: Duration = Duration.ofDays(1)
        private val TIPOS_SIMKL = listOf("movies", "shows", "anime")
        private val CAMPOS_SIMKL = listOf("completed", "removed_from_list")
        private val json = Json { ignoreUnknownKeys = true }

        /** Lo que cambia cuando cambia lo visto de una cuenta de Trakt. */
        fun marcaTrakt(a: TraktUltimasActividadesDto): String =
            "trakt:${a.movies?.watchedAt}|${a.episodes?.watchedAt}"
    }
}
