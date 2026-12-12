package app.balootv.movil.trakt

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import app.balootv.movil.datos.CachesDeCuenta
import app.balootv.movil.dominio.Limites
import app.balootv.movil.dominio.Servicio
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.security.KeyStore
import java.time.Instant
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** La sesión de Trakt de este móvil. Trakt da un token por aparato: el de la tele no se toca. */
data class SesionTrakt(
    val accessToken: String,
    val refreshToken: String,
    val caducaEn: Instant,
    val usuario: String,
) {
    // Nunca con los tokens dentro.
    override fun toString() = "SesionTrakt(usuario=$usuario, caducaEn=$caducaEn)"
}

/** Cifra la sesión antes de guardarla: en la app, con una clave del Keystore; en las pruebas, en claro. */
interface Cifrador {
    fun cifrar(texto: String): ByteArray
    fun descifrar(bytes: ByteArray): String
}

/**
 * AES-GCM con una clave de 256 bits que no sale del Keystore (alias `balootv-trakt`); el IV de 12 bytes va delante
 * del texto cifrado. `androidx.security-crypto` está deprecado desde la 1.1.0 (03 §2).
 */
class CifradorKeystore : Cifrador {

    override fun cifrar(texto: String): ByteArray {
        val cifra = Cipher.getInstance(TRANSFORMACION).apply { init(Cipher.ENCRYPT_MODE, clave()) }
        return cifra.iv + cifra.doFinal(texto.toByteArray(Charsets.UTF_8))
    }

    override fun descifrar(bytes: ByteArray): String {
        val cifra = Cipher.getInstance(TRANSFORMACION).apply {
            init(Cipher.DECRYPT_MODE, clave(), GCMParameterSpec(128, bytes, 0, IV))
        }
        return String(cifra.doFinal(bytes, IV, bytes.size - IV), Charsets.UTF_8)
    }

    private fun clave(): SecretKey {
        val almacen = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (almacen.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
        }.generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "balootv-trakt"
        const val TRANSFORMACION = "AES/GCM/NoPadding"
        const val IV = 12
    }
}

/**
 * Lo que las pantallas necesitan saber de la cuenta vinculada en este aparato, sea Trakt o SIMKL: cuál es (null si
 * ninguna) y si ha caducado (hay que volver a vincular).
 */
interface EstadoCuenta {
    val servicio: Flow<Servicio?>
    val caducada: Flow<Boolean>
}

/**
 * La sesión cifrada (JSON → [Cifrador] → base64) y, en claro, los límites de la cuenta y la marca de «caducada»:
 * Trakt rechazó la renovación y hay que volver a vincular. Si la sesión no se puede descifrar (otra clave, tras
 * restaurar el móvil), es como no tenerla.
 */
class AlmacenSesion(
    private val dataStore: DataStore<Preferences>,
    private val cifrador: Cifrador,
    private val caches: CachesDeCuenta,
) : EstadoCuenta {

    private val datos: Flow<Preferences> = dataStore.data.catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
    }

    val sesion: Flow<SesionTrakt?> = datos.map { it[SESION]?.let(::leer) }.distinctUntilChanged()

    override val caducada: Flow<Boolean> = datos.map { it[CADUCADA] == true && it[SESION] != null }.distinctUntilChanged()

    /** Trakt si hay sesión (las pruebas de pantallas la usan como la cuenta del aparato). */
    override val servicio: Flow<Servicio?> = sesion.map { if (it != null) Servicio.TRAKT else null }.distinctUntilChanged()

    val limites: Flow<Limites?> = datos.map { prefs ->
        prefs[LIMITES]?.let { runCatching { Json.decodeFromString<Limites>(it) }.getOrNull() }
    }.distinctUntilChanged()

    /** Guarda una sesión nueva o renovada; deja de estar caducada. */
    suspend fun guardar(sesion: SesionTrakt) {
        val guardada = Guardada(sesion.accessToken, sesion.refreshToken, sesion.caducaEn.epochSecond, sesion.usuario)
        val cifrada = Base64.getEncoder().encodeToString(cifrador.cifrar(Json.encodeToString(guardada)))
        dataStore.edit {
            it[SESION] = cifrada
            it.remove(CADUCADA)
        }
    }

    suspend fun guardarLimites(limites: Limites) {
        dataStore.edit { it[LIMITES] = Json.encodeToString(limites) }
    }

    suspend fun marcarCaducada() {
        dataStore.edit { if (it[SESION] != null) it[CADUCADA] = true }
    }

    /**
     * «Desvincular»: solo local, porque `oauth/revoke` exige el secreto que la app no tiene. Vacía las [CachesDeCuenta] (Inicio, Mi lista): la cuenta que se vincule después puede ser otra.
     */
    suspend fun borrar() {
        dataStore.edit {
            it.remove(SESION)
            it.remove(CADUCADA)
            it.remove(LIMITES)
        }
        caches.vaciar()
    }

    private fun leer(cifrada: String): SesionTrakt? = runCatching {
        val g = Json.decodeFromString<Guardada>(cifrador.descifrar(Base64.getDecoder().decode(cifrada)))
        SesionTrakt(g.accessToken, g.refreshToken, Instant.ofEpochSecond(g.caducaEnS), g.usuario)
    }.getOrNull()

    @Serializable
    private class Guardada(val accessToken: String, val refreshToken: String, val caducaEnS: Long, val usuario: String)

    private companion object {
        val SESION = stringPreferencesKey("sesion")
        val CADUCADA = booleanPreferencesKey("caducada")
        val LIMITES = stringPreferencesKey("limites")
    }
}
