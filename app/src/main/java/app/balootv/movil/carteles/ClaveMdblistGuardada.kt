package app.balootv.movil.carteles

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import app.balootv.cerebro.nota.AlmacenClaveMdblist
import app.balootv.movil.trakt.Cifrador
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import java.util.Base64

/**
 * La clave de MDBList de la persona, cifrada con el Keystore como las de los servicios y en su mismo almacén. No va en
 * los diseños guardados ni en ningún registro, y nunca se enseña. Si no se puede descifrar (Keystore borrado), es como
 * si no hubiera: hay que pegarla otra vez. Si no se puede cifrar, [guardar] lanza y no queda nada a medias.
 */
class ClaveMdblistGuardada(private val datos: DataStore<Preferences>, private val cifrador: Cifrador) : AlmacenClaveMdblist {

    override suspend fun leer(): String? =
        datos.data.catch { emit(emptyPreferences()) }.first()[CLAVE]
            ?.let { g -> runCatching { cifrador.descifrar(Base64.getDecoder().decode(g)) }.getOrNull() }
            ?.takeIf { it.isNotBlank() }

    override suspend fun guardar(clave: String) {
        val cifrada = Base64.getEncoder().encodeToString(cifrador.cifrar(clave))
        datos.edit { it[CLAVE] = cifrada }
    }

    override suspend fun quitar() {
        datos.edit { it.remove(CLAVE) }
    }

    private companion object {
        val CLAVE = stringPreferencesKey("clave_cifrada_mdblist")
    }
}
