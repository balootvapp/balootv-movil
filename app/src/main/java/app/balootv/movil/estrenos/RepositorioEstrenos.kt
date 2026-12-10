package app.balootv.movil.estrenos

import app.balootv.movil.datos.EstrenosCacheDao
import app.balootv.movil.datos.entidades.EstrenosCacheEntidad
import app.balootv.movil.dominio.Ideas
import app.balootv.movil.dominio.Periodo
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.dominio.SerieEstrenos
import app.balootv.movil.dominio.SinConexion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Los estrenos de las series vistas, para la fila de temporada nueva de Ideas, los próximos estrenos y sus avisos. */
interface RepositorioEstrenos {
    /** Lo guardado; vacío si nunca se pidió. */
    fun series(): Flow<List<SerieEstrenos>>

    /** Pide si lo guardado es de otro día de Madrid (o no hay nada); sin red lanza [SinConexion] y se queda lo guardado. */
    suspend fun refrescarSiToca()
}

@Singleton
class RepositorioEstrenosRoom @Inject constructor(
    private val fuente: FuenteEstrenos,
    private val dao: EstrenosCacheDao,
    private val reloj: Reloj,
) : RepositorioEstrenos {

    // Avisos e Ideas pueden pedirlo a la vez al abrir la app: una sola petición.
    private val pidiendo = Mutex()

    override fun series(): Flow<List<SerieEstrenos>> = dao.leer().map { entidad ->
        entidad?.let { descodificar(it.json) }.orEmpty()
    }

    override suspend fun refrescarSiToca() = pidiendo.withLock {
        val pedidoEn = dao.leer().first()?.let { Instant.ofEpochMilli(it.pedidoEn) }
        if (!Ideas.hayQueRefrescar(reloj.ahora(), pedidoEn, Periodo.DIA)) return@withLock
        val series = fuente.recoger()
        dao.guardar(EstrenosCacheEntidad(json = json.encodeToString(LISTA, series), pedidoEn = reloj.ahora().toEpochMilli()))
    }

    private fun descodificar(texto: String): List<SerieEstrenos>? =
        try {
            json.decodeFromString(LISTA, texto)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        val LISTA = ListSerializer(SerieEstrenos.serializer())
    }
}
