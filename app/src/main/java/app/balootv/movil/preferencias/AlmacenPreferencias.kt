package app.balootv.movil.preferencias

import androidx.datastore.core.DataMigration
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
import app.balootv.cerebro.reproduccion.AjusteImagen
import app.balootv.movil.ui.tema.Apariencia
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/** Qué calidad se descarga: 1080p (por defecto, ocupa menos) o la mejor que haya. */
enum class CalidadDescarga { HD, MEJOR }

/**
 * Los ajustes de la app que no son de Trakt ni de avisos: apariencia, descargas y el catálogo. [generosPeliculas] y
 * [generosSeries]: las claves de los géneros con fila (`ConfigCatalogo.generos`); null, los de siempre.
 */
data class Preferencias(
    val apariencia: Apariencia = Apariencia.OSCURO,
    val calidadDescarga: CalidadDescarga = CalidadDescarga.HD,
    val soloWifi: Boolean = true,
    val soloEstrenoDigital: Boolean = false,
    val generosPeliculas: Set<String>? = null,
    val generosSeries: Set<String>? = null,
    /** Cómo llena la imagen la pantalla en el reproductor; se recuerda para lo siguiente que se vea. */
    val ajusteImagen: AjusteImagen = AjusteImagen.AJUSTAR,
) {
    /** Lo que el catálogo tiene que saber: las opciones de Ajustes › Catálogo, siempre en uso. */
    fun opcionesCatalogo(): OpcionesCatalogo = OpcionesCatalogo(soloEstrenoDigital, generosPeliculas, generosSeries)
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
                soloEstrenoDigital = p[SOLO_ESTRENO_DIGITAL] ?: false,
                generosPeliculas = p[GENEROS_PELICULAS],
                generosSeries = p[GENEROS_SERIES],
                ajusteImagen = AjusteImagen.de(p[AJUSTE_IMAGEN]),
            )
        }

    suspend fun apariencia(valor: Apariencia) = dataStore.edit { it[APARIENCIA] = valor.name }
    suspend fun calidadDescarga(valor: CalidadDescarga) = dataStore.edit { it[CALIDAD] = valor.name }
    suspend fun soloWifi(valor: Boolean) = dataStore.edit { it[SOLO_WIFI] = valor }
    suspend fun soloEstrenoDigital(valor: Boolean) = dataStore.edit { it[SOLO_ESTRENO_DIGITAL] = valor }
    suspend fun ajusteImagen(valor: AjusteImagen) = dataStore.edit { it[AJUSTE_IMAGEN] = valor.name }

    /** Marca o desmarca el género [clave] en las filas de [tipo]. */
    suspend fun alternarGenero(tipo: TipoFila, clave: String) = dataStore.edit {
        val k = if (tipo == TipoFila.PELICULA) GENEROS_PELICULAS else GENEROS_SERIES
        it[k] = OpcionesAvanzadas.alternar(tipo, it[k], clave)
    }

    /**
     * El «Modo avanzado» se quitó y sus opciones están siempre en uso. Para que quien lo tenía
     * apagado no note nada, al abrir el almacén la primera vez: apagado (o sin tocar), las opciones vuelven a su valor
     * por defecto; encendido, se conservan. En los dos casos se borra la clave, así que corre una sola vez.
     */
    object MigracionModoAvanzado : DataMigration<Preferences> {
        override suspend fun shouldMigrate(currentData: Preferences): Boolean = MODO_AVANZADO in currentData
        override suspend fun migrate(currentData: Preferences): Preferences = sinModoAvanzado(currentData)
        override suspend fun cleanUp() = Unit
    }

    companion object {
        /** [p] sin la clave del modo avanzado y, si estaba apagado, sin las opciones que guardó. */
        fun sinModoAvanzado(p: Preferences): Preferences {
            val m = p.toMutablePreferences()
            if (m[MODO_AVANZADO] != true) {
                m.remove(SOLO_ESTRENO_DIGITAL)
                m.remove(GENEROS_PELICULAS)
                m.remove(GENEROS_SERIES)
            }
            m.remove(MODO_AVANZADO)
            return m.toPreferences()
        }

        private val APARIENCIA = stringPreferencesKey("apariencia")
        private val CALIDAD = stringPreferencesKey("calidad_descarga")
        private val SOLO_WIFI = booleanPreferencesKey("solo_wifi")
        private val MODO_AVANZADO = booleanPreferencesKey("modo_avanzado")
        private val SOLO_ESTRENO_DIGITAL = booleanPreferencesKey("solo_estreno_digital")
        private val GENEROS_PELICULAS = stringSetPreferencesKey("generos_peliculas")
        private val GENEROS_SERIES = stringSetPreferencesKey("generos_series")
        private val AJUSTE_IMAGEN = stringPreferencesKey("ajuste_imagen")

        private inline fun <reified E : Enum<E>> enumOr(nombre: String?, porDefecto: E): E =
            enumValues<E>().firstOrNull { it.name == nombre } ?: porDefecto
    }
}
