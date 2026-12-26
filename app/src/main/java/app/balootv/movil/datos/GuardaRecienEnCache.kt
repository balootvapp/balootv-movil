package app.balootv.movil.datos

import app.balootv.movil.datos.entidades.InicioCacheEntidad
import app.balootv.movil.dominio.GuardaRecien
import app.balootv.movil.dominio.RecienVisto
import app.balootv.movil.dominio.Reloj
import kotlinx.coroutines.flow.first
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.Duration
import javax.inject.Inject

/**
 * Lo recién visto, en la caché de Inicio: es de la cuenta y se vacía con ella (`CachesDeCuenta`). Solo lo que sigue
 * dentro de [RecienVisto.VENTANA]; lo que no se entiende (otra versión) cuenta como nada.
 */
class GuardaRecienEnCache @Inject constructor(private val dao: InicioCacheDao, private val reloj: Reloj) : GuardaRecien {

    override suspend fun leer(): List<RecienVisto> {
        val texto = dao.leer(CLAVE).first()?.json ?: return emptyList()
        val ahora = reloj.ahora()
        return runCatching { json.decodeFromString(LISTA, texto) }.getOrDefault(emptyList())
            .filter { Duration.between(it.en, ahora) <= RecienVisto.VENTANA }
    }

    override suspend fun guardar(puntos: List<RecienVisto>) {
        val ahora = reloj.ahora()
        val vigentes = puntos.filter { Duration.between(it.en, ahora) <= RecienVisto.VENTANA }
        dao.guardar(InicioCacheEntidad(CLAVE, json.encodeToString(LISTA, vigentes), ahora.toEpochMilli(), sinConexion = false))
    }

    companion object {
        const val CLAVE = "recien_vistos"
        private val LISTA = ListSerializer(RecienVisto.serializer())
        private val json = Json { ignoreUnknownKeys = true }
    }
}
