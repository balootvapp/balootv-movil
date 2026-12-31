package app.balootv.movil.dominio

import app.balootv.movil.datos.InicioCacheDao
import app.balootv.movil.datos.entidades.InicioCacheEntidad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Un episodio marcado a mano en este aparato como visto o no visto, como lo numera la tele. */
@Serializable
data class MarcaEpisodio(
    val clave: String,
    val temporada: Int,
    val numero: Int,
    val visto: Boolean,
    @Serializable(with = InstanteIso::class) val en: Instant,
) {
    /** Con cuenta es un puente, como lo recién visto: después manda lo que diga ella. Sin cuenta no hay nadie más que lo sepa. */
    fun vale(conCuenta: Boolean, porSubir: Boolean, ahora: Instant): Boolean =
        !conCuenta || porSubir || Duration.between(en, ahora) <= RecienVisto.VENTANA
}

/**
 * Los episodios marcados a mano desde su menú, por serie (`Titulo.clave`). Van encima de lo que diga la cuenta, que tarda en
 * enterarse. Se guardan en la caché de Inicio, así que se van solos al cambiar de cuenta (`CachesDeCuenta`).
 */
@Singleton
class MarcasEpisodios @Inject constructor(private val dao: InicioCacheDao, private val reloj: Reloj) {
    private val turno = Mutex()

    fun de(clave: String): Flow<List<MarcaEpisodio>> =
        dao.leer(CLAVE).map { e -> e?.let { leer(it.json) }.orEmpty().filter { it.clave == clave } }.distinctUntilChanged().flowOn(Dispatchers.Default)

    /** Las que valen ahora ([MarcaEpisodio.vale]): [porSubir] son las claves con algo en la cola. */
    fun vigentes(clave: String, conCuenta: Flow<Boolean>, porSubir: Flow<Set<String>>): Flow<List<MarcaEpisodio>> =
        combine(de(clave), conCuenta, porSubir) { marcas, cuenta, cola -> marcas.filter { it.vale(cuenta, clave in cola, reloj.ahora()) } }
            .distinctUntilChanged()

    /** Deja [episodios] marcados, en lugar de lo que hubiera de ellos. */
    suspend fun poner(clave: String, episodios: Collection<Pair<Int, Int>>, visto: Boolean) = cambiar { antes ->
        val estos = episodios.toSet()
        antes.filterNot { it.clave == clave && (it.temporada to it.numero) in estos } +
            estos.map { (t, n) -> MarcaEpisodio(clave, t, n, visto, reloj.ahora()) }
    }

    /** La serie entera se ha marcado como vista o no vista: lo de cada episodio ya no cuenta. */
    suspend fun olvidar(clave: String) = cambiar { antes -> antes.filterNot { it.clave == clave } }

    private suspend fun cambiar(cambio: (List<MarcaEpisodio>) -> List<MarcaEpisodio>) = turno.withLock {
        val antes = dao.leer(CLAVE).first()?.let { leer(it.json) }.orEmpty()
        val despues = cambio(antes)
        if (despues != antes) dao.guardar(InicioCacheEntidad(CLAVE, json.encodeToString(LISTA, despues), reloj.ahora().toEpochMilli(), sinConexion = false))
    }

    private fun leer(texto: String): List<MarcaEpisodio> =
        try {
            json.decodeFromString(LISTA, texto)
        } catch (_: SerializationException) {
            emptyList()
        } catch (_: IllegalArgumentException) {
            emptyList()
        }

    private companion object {
        const val CLAVE = "marcas_episodios"
        val LISTA = ListSerializer(MarcaEpisodio.serializer())
        val json = Json { ignoreUnknownKeys = true }
    }
}
