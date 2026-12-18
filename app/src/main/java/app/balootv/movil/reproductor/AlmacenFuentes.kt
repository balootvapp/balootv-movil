package app.balootv.movil.reproductor

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import app.balootv.cerebro.addons.PlantillaFuente
import app.balootv.movil.trakt.Cifrador
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import java.util.Base64
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * Las fuentes que ha pegado el usuario, tal cual (con `{torbox}`, `{realdebrid}`, `{premiumize}` o `{alldebrid}` si lo llevaban), en orden. La app no trae ninguna.
 * Van cifradas como la clave del servicio: una dirección pegada puede llevar la clave dentro.
 */
@Singleton
class AlmacenFuentes @Inject constructor(
    @Named("torbox") private val datos: DataStore<Preferences>,
    private val cifrador: Cifrador,
) {
    private val _plantillas = MutableStateFlow<List<String>>(emptyList())
    val plantillas: StateFlow<List<String>> = _plantillas.asStateFlow()

    /** Las de ahora, para el motor (que no puede esperar a DataStore). */
    fun actuales(): List<String> = _plantillas.value

    /** Al arrancar la app. Si no se puede descifrar (Keystore borrado), se olvidan: hay que pegarlas otra vez. */
    suspend fun cargar() {
        val guardadas = datos.data.catch { emit(emptyPreferences()) }.first()[FUENTES] ?: return
        val texto = runCatching { cifrador.descifrar(Base64.getDecoder().decode(guardadas)) }.getOrNull().orEmpty()
        _plantillas.value = PlantillaFuente.leerLista(texto)
    }

    /** Guarda lo pegado: una dirección por línea; vacío, las quita todas. Devuelve las que han quedado. */
    suspend fun guardar(texto: String): List<String> {
        val lista = PlantillaFuente.leerLista(texto)
        datos.edit { p ->
            if (lista.isEmpty()) p.remove(FUENTES)
            else p[FUENTES] = Base64.getEncoder().encodeToString(cifrador.cifrar(lista.joinToString("\n")))
        }
        _plantillas.value = lista
        return lista
    }

    private companion object {
        val FUENTES = stringPreferencesKey("fuentes_cifradas")
    }
}
