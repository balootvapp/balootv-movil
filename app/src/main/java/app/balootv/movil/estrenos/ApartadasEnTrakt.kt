package app.balootv.movil.estrenos

import app.balootv.cerebro.inicio.CuentaQueAparta
import app.balootv.cerebro.inicio.PaginasOcultas
import app.balootv.cerebro.inicio.RespuestaApartar
import app.balootv.cerebro.inicio.SerieDeCuenta
import app.balootv.cerebro.inicio.SeriesDeTmdb
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.tmdb.RepositorioTitulos
import app.balootv.movil.trakt.TraktApi
import app.balootv.movil.trakt.dto.TraktHiddenItemDto
import app.balootv.movil.trakt.dto.TraktIdsDto
import app.balootv.movil.trakt.dto.TraktSyncItemDto
import app.balootv.movil.trakt.dto.TraktSyncItemsDto
import kotlinx.coroutines.CancellationException

/**
 * Las series que no se siguen, en Trakt: las que se quitan de su calendario (`users/hidden/calendar`). [usuario], el de la
 * sesión de Trakt aunque haya caducado (no contesta, pero no se olvida nada de ella); null sin ella. Con SIMKL, que no tiene
 * nada igual, no hay a quién decírselo y se quedan en el aparato.
 */
class ApartadasEnTrakt(private val api: TraktApi, private val usuario: suspend () -> String?) : CuentaQueAparta {
    override suspend fun clave(): String? = usuario()?.let { "trakt:$it" }

    override suspend fun seguir(tmdb: Int, seguir: Boolean): RespuestaApartar {
        val cuerpo = TraktSyncItemsDto(shows = listOf(TraktSyncItemDto(ids = TraktIdsDto(tmdb = tmdb))))
        val r = pedir { if (seguir) api.devolverAlCalendario(cuerpo) else api.quitarDelCalendario(cuerpo) } ?: return RespuestaApartar.SIN_RESPUESTA
        return RespuestaApartar.deTrakt(r.code(), r.body()?.noEstan?.shows.orEmpty().size)
    }

    override suspend fun apartadas(): List<SerieDeCuenta>? =
        api.seriesOcultas(PaginasOcultas.SECCION)?.mapNotNull { it.show }?.map { SerieDeCuenta(it.ids?.tmdb, it.ids?.imdb, it.title.orEmpty()) }
}

/** Las series ocultas de [seccion] (`calendar`, `dropped`), todas; null si alguna página falla o no es una lista. */
internal suspend fun TraktApi.seriesOcultas(seccion: String): List<TraktHiddenItemDto>? = PaginasOcultas.todas { pagina ->
    val r = pedir { getOcultas(seccion, pagina, limite = PaginasOcultas.POR_PAGINA) }?.takeIf { it.isSuccessful }
    r?.body()?.let { it to r.headers()["X-Pagination-Page-Count"]?.toIntOrNull() }
}

/** Sin red, o con una respuesta buena que no es lo que se esperaba (la página de entrada de un wifi), null. */
private suspend fun <T> pedir(hacer: suspend () -> T): T? = try {
    hacer()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}

/** El número y el nombre de una serie, de TMDB. */
class SeriesDeTmdbMovil(private val titulos: RepositorioTitulos) : SeriesDeTmdb {
    override suspend fun numero(imdb: String): Int? = titulos.porImdb(imdb)?.takeIf { it.tipo == Tipo.SERIE }?.ids?.tmdb
    override suspend fun nombre(tmdb: Int): String? = titulos.ficha(Tipo.SERIE, tmdb)?.titulo?.ifBlank { null }
}
