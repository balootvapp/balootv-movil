package app.balootv.movil.simkl

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import app.balootv.cerebro.simkl.AlmacenSesionSimkl
import app.balootv.cerebro.simkl.SesionSimkl
import app.balootv.movil.datos.CachesDeCuenta
import app.balootv.movil.trakt.Cifrador
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.time.Instant
import java.util.Base64

/**
 * La sesión de SIMKL de este aparato, cifrada como la de Trakt (JSON → [Cifrador] → base64) en su propio DataStore
 * (`simkl`), y la marca de «caducada»: SIMKL rechazó la renovación y hay que volver a vincular. La lee y la renueva
 * `ClienteSimkl` (de `:cerebro`); si no se puede descifrar, es como no tenerla.
 */
class AlmacenSimkl(
    private val dataStore: DataStore<Preferences>,
    private val cifrador: Cifrador,
    private val caches: CachesDeCuenta,
) : AlmacenSesionSimkl {

    private val datos: Flow<Preferences> = dataStore.data.catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
    }

    val sesion: Flow<SesionSimkl?> = datos.map { it[SESION]?.let(::leer) }.distinctUntilChanged()

    val caducada: Flow<Boolean> = datos.map { it[CADUCADA] == true && it[SESION] != null }.distinctUntilChanged()

    override suspend fun leer(): SesionSimkl? = sesion.first()

    /** Guarda una sesión nueva o renovada; deja de estar caducada. */
    override suspend fun guardar(sesion: SesionSimkl) {
        val guardada = Guardada(
            sesion.accessToken, sesion.refreshToken, sesion.caducaEn.epochSecond, sesion.usuario, sesion.idCuenta, sesion.plan,
        )
        val cifrada = Base64.getEncoder().encodeToString(cifrador.cifrar(Json.encodeToString(guardada)))
        dataStore.edit {
            it[SESION] = cifrada
            it.remove(CADUCADA)
        }
    }

    override suspend fun marcarCaducada() {
        dataStore.edit { if (it[SESION] != null) it[CADUCADA] = true }
    }

    /**
     * «Desvincular», solo en este aparato (el permiso caduca solo en SIMKL). Vacía las [CachesDeCuenta] (Inicio, Mi
     * lista): la cuenta que se vincule después puede ser otra, u otro servicio. La cola y lo apuntado se quedan.
     */
    suspend fun borrar() {
        dataStore.edit {
            it.remove(SESION)
            it.remove(CADUCADA)
        }
        caches.vaciar()
    }

    private fun leer(cifrada: String): SesionSimkl? = runCatching {
        val g = Json.decodeFromString<Guardada>(cifrador.descifrar(Base64.getDecoder().decode(cifrada)))
        SesionSimkl(g.accessToken, g.refreshToken, Instant.ofEpochSecond(g.caducaEnS), g.usuario, g.idCuenta, g.plan)
    }.getOrNull()

    @Serializable
    private class Guardada(
        val accessToken: String,
        val refreshToken: String,
        val caducaEnS: Long,
        val usuario: String,
        val idCuenta: Long? = null,
        val plan: String? = null,
    )

    private companion object {
        val SESION = stringPreferencesKey("sesion")
        val CADUCADA = booleanPreferencesKey("caducada")
    }
}
