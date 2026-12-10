package app.balootv.movil.preferencias

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import app.balootv.cerebro.catalogo.OpcionesAvanzadas
import app.balootv.cerebro.catalogo.OpcionesCatalogo
import app.balootv.cerebro.catalogo.TipoFila
import app.balootv.movil.ui.tema.Apariencia
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/** Qué calidad se descarga: 1080p (por defecto, ocupa menos) o la mejor que haya. */
enum class CalidadDescarga { HD, MEJOR }

/**
 * Los ajustes de la app que no son de Trakt ni de avisos: apariencia, descargas y el modo avanzado (apagado, el
 * catálogo de siempre aunque haya opciones guardadas). [generosPeliculas] y [generosSeries]: las claves de los géneros
 * con fila (`ConfigCatalogo.generos`); null, los de siempre.
 */
data class Preferencias(
    val apariencia: Apariencia = Apariencia.OSCURO,
    val calidadDescarga: CalidadDescarga = CalidadDescarga.HD,
    val soloWifi: Boolean = true,
    val modoAvanzado: Boolean = false,
    val soloEstrenoDigital: Boolean = false,
    val generosPeliculas: Set<String>? = null,
    val generosSeries: Set<String>? = null,
) {
    /** Lo que el catálogo tiene que saber del modo avanzado. */
    fun opcionesCatalogo(): OpcionesCatalogo =
        if (!modoAvanzado) OpcionesCatalogo() else OpcionesCatalogo(soloEstrenoDigital, generosPeliculas, generosSeries)
}

/** Las [Preferencias] en su DataStore (`preferencias`). Un valor que no se entiende vuelve al de por defecto. */
class AlmacenPreferencias(private val dataStore: DataStore<Preferences>) {

    val preferencias: Flow<Preferencias> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { p ->
            Preferencias(
                apariencia = enumOr(p[APARIENCIA], Apariencia.OSCURO),
                calidadDescarga = enumOr(p[CALIDAD], CalidadDescarga.HD),
                soloWifi = p[SOLO_WIFI] ?: true,
                modoAvanzado = p[MODO_AVANZADO] ?: false,
                soloEstrenoDigital = p[SOLO_ESTRENO_DIGITAL] ?: false,
                generosPeliculas = p[GENEROS_PELICULAS],
                generosSeries = p[GENEROS_SERIES],
            )
        }

    suspend fun apariencia(valor: Apariencia) = dataStore.edit { it[APARIENCIA] = valor.name }
    suspend fun calidadDescarga(valor: CalidadDescarga) = dataStore.edit { it[CALIDAD] = valor.name }
    suspend fun soloWifi(valor: Boolean) = dataStore.edit { it[SOLO_WIFI] = valor }
    suspend fun modoAvanzado(valor: Boolean) = dataStore.edit { it[MODO_AVANZADO] = valor }
    suspend fun soloEstrenoDigital(valor: Boolean) = dataStore.edit { it[SOLO_ESTRENO_DIGITAL] = valor }

    /** Marca o desmarca el género [clave] en las filas de [tipo]. */
    suspend fun alternarGenero(tipo: TipoFila, clave: String) = dataStore.edit {
        val k = if (tipo == TipoFila.PELICULA) GENEROS_PELICULAS else GENEROS_SERIES
        it[k] = OpcionesAvanzadas.alternar(tipo, it[k], clave)
    }

    private companion object {
        val APARIENCIA = stringPreferencesKey("apariencia")
        val CALIDAD = stringPreferencesKey("calidad_descarga")
        val SOLO_WIFI = booleanPreferencesKey("solo_wifi")
        val MODO_AVANZADO = booleanPreferencesKey("modo_avanzado")
        val SOLO_ESTRENO_DIGITAL = booleanPreferencesKey("solo_estreno_digital")
        val GENEROS_PELICULAS = stringSetPreferencesKey("generos_peliculas")
        val GENEROS_SERIES = stringSetPreferencesKey("generos_series")

        inline fun <reified E : Enum<E>> enumOr(nombre: String?, porDefecto: E): E =
            enumValues<E>().firstOrNull { it.name == nombre } ?: porDefecto
    }
}
