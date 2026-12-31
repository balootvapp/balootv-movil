package app.balootv.movil.ui.bienvenida

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import app.balootv.cerebro.simkl.ConfigSimkl
import app.balootv.movil.simkl.AlmacenSimkl
import app.balootv.movil.trakt.AlmacenSesion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Los pasos de la bienvenida, en su orden: los dos idiomas, lo que hace falta para reproducir y, al final, Trakt o SIMKL (opcional). */
enum class PasoBienvenida {
    IDIOMA_APLICACION, CONTENIDO, SERVICIO, FUENTES, TRAKT;

    val numero: Int get() = ordinal + 1
    val ultimo: Boolean get() = this == entries.last()
    fun siguiente(): PasoBienvenida? = entries.getOrNull(ordinal + 1)
    fun anterior(): PasoBienvenida? = entries.getOrNull(ordinal - 1)
}

/** Si la bienvenida ya se vio (o se saltó). Solo se enseña sola la primera vez; luego, desde Ajustes. */
@Singleton
class AlmacenBienvenida internal constructor(private val datos: DataStore<Preferences>) {

    @Inject constructor(@ApplicationContext contexto: Context) :
        this(PreferenceDataStoreFactory.create { contexto.preferencesDataStoreFile("bienvenida") })

    val hecha: Flow<Boolean> = datos.data.catch { emit(emptyPreferences()) }.map { it[HECHA] == true }.distinctUntilChanged()

    suspend fun terminar() {
        datos.edit { it[HECHA] = true }
    }

    private companion object {
        val HECHA = booleanPreferencesKey("hecha")
    }
}

@HiltViewModel
class BienvenidaViewModel @Inject constructor(
    private val almacen: AlmacenBienvenida,
    sesion: AlmacenSesion,
    simkl: AlmacenSimkl,
    configSimkl: ConfigSimkl,
) : ViewModel() {

    /** Null mientras se lee: no se enseña ni la bienvenida ni el Inicio. */
    val hecha: StateFlow<Boolean?> = almacen.hecha.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** La cuenta vinculada (de Trakt o de SIMKL), ya dicha para el último paso; null sin ninguna. */
    val vinculado: StateFlow<Escrito?> = combine(sesion.sesion, simkl.sesion) { t, s ->
        when {
            s != null -> Escrito { Frases.cuentas.vinculadoA("SIMKL", s.usuario.takeIf { it.isNotBlank() }) }
            t != null -> Escrito { Frases.cuentas.vinculadoA("Trakt", t.usuario.takeIf { it.isNotBlank() }) }
            else -> null
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Sin el identificador de SIMKL al compilar, solo se ofrece Trakt. */
    val simklDisponible: Boolean = configSimkl.disponible

    fun terminar() {
        viewModelScope.launch { almacen.terminar() }
    }
}
