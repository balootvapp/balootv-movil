package app.balootv.movil.preferencias

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import app.balootv.movil.ui.tema.Apariencia
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/** Qué calidad se descarga: 1080p (por defecto, ocupa menos) o la mejor que haya. */
enum class CalidadDescarga { HD, MEJOR }

/** Los ajustes de la app que no son de Trakt ni de avisos: apariencia y descargas. */
data class Preferencias(
    val apariencia: Apariencia = Apariencia.OSCURO,
    val calidadDescarga: CalidadDescarga = CalidadDescarga.HD,
    val soloWifi: Boolean = true,
)

/** Las [Preferencias] en su DataStore (`preferencias`). Un valor que no se entiende vuelve al de por defecto. */
class AlmacenPreferencias(private val dataStore: DataStore<Preferences>) {

    val preferencias: Flow<Preferencias> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { p ->
            Preferencias(
                apariencia = enumOr(p[APARIENCIA], Apariencia.OSCURO),
                calidadDescarga = enumOr(p[CALIDAD], CalidadDescarga.HD),
                soloWifi = p[SOLO_WIFI] ?: true,
            )
        }

    suspend fun apariencia(valor: Apariencia) = dataStore.edit { it[APARIENCIA] = valor.name }
    suspend fun calidadDescarga(valor: CalidadDescarga) = dataStore.edit { it[CALIDAD] = valor.name }
    suspend fun soloWifi(valor: Boolean) = dataStore.edit { it[SOLO_WIFI] = valor }

    private companion object {
        val APARIENCIA = stringPreferencesKey("apariencia")
        val CALIDAD = stringPreferencesKey("calidad_descarga")
        val SOLO_WIFI = booleanPreferencesKey("solo_wifi")

        inline fun <reified E : Enum<E>> enumOr(nombre: String?, porDefecto: E): E =
            enumValues<E>().firstOrNull { it.name == nombre } ?: porDefecto
    }
}
