package app.balootv.movil.trakt

import app.balootv.movil.datos.OperacionPendienteDao
import app.balootv.movil.dominio.DevolverSerie
import app.balootv.movil.dominio.Operacion
import app.balootv.movil.dominio.Titulo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import retrofit2.Response
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Ajustes › Series ocultas: las series que Trakt tiene ocultas en las secciones que mira «Seguir viendo» (las de
 * «Quitar de Seguir viendo», en el móvil o en la tele), y «Devolver», que pasa por la cola de subida como las demás
 * escrituras. Lo que espera en la cola para devolverse ya no se lista.
 */
class SeriesOcultas @Inject constructor(
    private val api: TraktApi,
    private val cola: ColaEscrituras,
    private val operaciones: OperacionPendienteDao,
    private val subida: ProgramadorSubida,
) {
    /** Las ocultas, sin repetir y por orden de nombre. Sin red o con Trakt caído, [IOException]. */
    suspend fun leer(): List<Titulo> {
        val devueltas = operaciones.todas().mapNotNull { Operacion.desdeJson(it.json) as? DevolverSerie }.map { it.clave }.toSet()
        return SECCIONES_OCULTAS.flatMap { seccion -> paginas { api.getOcultas(seccion, it) } }
            .mapNotNull { tituloMinimo(null, it.show) }
            .filter { it.ids.tmdb != null && it.clave !in devueltas }
            .distinctBy { it.clave }
            .sortedBy { it.titulo.lowercase() }
    }

    /** La devuelve a «Seguir viendo»: a la cola y a subir. */
    suspend fun devolver(serie: Titulo) {
        val tmdb = serie.ids.tmdb ?: return
        cola.encolar(DevolverSerie(tmdb))
        subida.programar()
    }

    private suspend fun <T> paginas(pedir: suspend (Int) -> Response<List<T>>): List<T> = buildList {
        var pagina = 1
        do {
            val r = pedir(pagina)
            if (!r.isSuccessful) throw IOException("Trakt respondió ${r.code()}")
            addAll(r.body().orEmpty())
            val total = r.headers()["X-Pagination-Page-Count"]?.toIntOrNull() ?: 1
            pagina++
        } while (pagina <= total && pagina <= MAX_PAGINAS)
    }

    private companion object {
        const val MAX_PAGINAS = 10
    }
}

/**
 * Cuántas escrituras sin subir de otra cuenta se descartaron al vincular (`ColaEscrituras.olvidarOtrasCuentas`), para
 * el aviso de Ajustes. Solo en memoria: se dice una vez, al volver de vincular.
 */
@Singleton
class AvisoVinculacion @Inject constructor() {
    private val _descartadas = MutableStateFlow(0)
    val descartadas: StateFlow<Int> = _descartadas.asStateFlow()

    fun anotar(n: Int) {
        _descartadas.value = n
    }

    fun visto() {
        _descartadas.value = 0
    }

    companion object {
        /** El texto del aviso; null sin nada descartado. */
        fun texto(n: Int): String? = when {
            n <= 0 -> null
            n == 1 -> "Había 1 cambio sin subir de la cuenta anterior de Trakt y se ha descartado: no se escribe en esta."
            else -> "Había $n cambios sin subir de la cuenta anterior de Trakt y se han descartado: no se escriben en esta."
        }
    }
}
