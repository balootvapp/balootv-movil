package app.balootv.movil.ui.ajustes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.balootv.cerebro.ajustes.ResumenAjustes
import app.balootv.cerebro.catalogo.ConfigCatalogo
import app.balootv.cerebro.catalogo.OpcionesAvanzadas
import app.balootv.cerebro.catalogo.TipoFila
import app.balootv.movil.preferencias.AlmacenPreferencias
import app.balootv.movil.preferencias.Preferencias
import app.balootv.movil.ui.componentes.ChipFiltro
import app.balootv.movil.ui.tema.Apariencia
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Texto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PreferenciasViewModel @Inject constructor(private val almacen: AlmacenPreferencias) : ViewModel() {
    val preferencias: StateFlow<Preferencias> =
        almacen.preferencias.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Preferencias())

    fun apariencia(valor: Apariencia) {
        viewModelScope.launch { almacen.apariencia(valor) }
    }

    fun soloEstrenoDigital(si: Boolean) {
        viewModelScope.launch { almacen.soloEstrenoDigital(si) }
    }

    fun alternarGenero(tipo: TipoFila, clave: String) {
        viewModelScope.launch { almacen.alternarGenero(tipo, clave) }
    }
}

/**
 * Ajustes › Catálogo: ocultar las películas sin estreno digital y qué géneros tienen fila en Películas y en Series.
 * Siempre a la vista (el «Modo avanzado» se quitó). Se guarda al tocar.
 */
@Composable
fun ColumnScope.SeccionCatalogo(viewModel: PreferenciasViewModel = hiltViewModel()) {
    val prefs by viewModel.preferencias.collectAsStateWithLifecycle()
    GrupoAjustes {
        FilaInterruptor(OpcionesAvanzadas.ESTRENO, OpcionesAvanzadas.AYUDA_ESTRENO, prefs.soloEstrenoDigital, viewModel::soloEstrenoDigital)
    }
    listOf(
        Triple(TipoFila.PELICULA, OpcionesAvanzadas.GENEROS_PELICULAS, prefs.generosPeliculas),
        Triple(TipoFila.SERIE, OpcionesAvanzadas.GENEROS_SERIES, prefs.generosSeries),
    ).forEach { (tipo, titulo, guardados) ->
        val elegidos = ConfigCatalogo.generosElegidos(tipo, guardados)
        GrupoAjustes(titulo) {
            Bloque {
                if (tipo == TipoFila.PELICULA) {
                    Texto(OpcionesAvanzadas.AYUDA_GENEROS, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 6.dp))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ConfigCatalogo.generos(tipo).forEach { g ->
                        ChipFiltro(OpcionesAvanzadas.nombre(g, tipo), elegido = g.clave in elegidos, onClick = { viewModel.alternarGenero(tipo, g.clave) })
                    }
                }
            }
        }
    }
}

/** Ajustes › Apariencia, en su pantalla o en el panel: las tres opciones con la elegida marcada. */
@Composable
fun ColumnScope.SeccionApariencia(viewModel: PreferenciasViewModel = hiltViewModel()) {
    val prefs by viewModel.preferencias.collectAsStateWithLifecycle()
    ExplicacionAjustes("Oscuro es el de siempre; «Como el sistema» cambia con el modo del aparato.")
    GrupoAjustes {
        Apariencia.entries.forEachIndexed { i, opcion ->
            if (i > 0) SeparadorAjustes(conIcono = false)
            FilaOpcion(nombreApariencia(opcion), prefs.apariencia == opcion, { viewModel.apariencia(opcion) })
        }
    }
}

/** Ajustes › Acerca de: la versión, el código, repetir los primeros pasos y los créditos. */
@Composable
fun ColumnScope.SeccionAcercaDe(acciones: AccionesAjustes, viewModel: AjustesViewModel = hiltViewModel()) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val enlaces = LocalUriHandler.current
    var sinNavegador by remember { mutableStateOf(false) }
    GrupoAjustes {
        FilaAjuste(
            ResumenAjustes.acercaDe(estado.version) + if (estado.depuracion) " · depuración" else "",
            TextosAcercaDe.DESCRIPCION,
        )
        SeparadorAjustes(conIcono = false)
        FilaAjuste(
            "Ver el código", TextosAcercaDe.CODIGO.removePrefix("https://"),
            // Sin navegador, `openUri` lanza una excepción: se dice la dirección en vez de cerrar la app.
            onClick = { sinNavegador = runCatching { enlaces.openUri(TextosAcercaDe.CODIGO) }.isFailure },
        )
        SeparadorAjustes(conIcono = false)
        FilaAjuste("Repetir los primeros pasos", "El servicio, las fuentes y la cuenta, como el primer día", onClick = acciones.onPrimerosPasos)
        SeparadorAjustes(conIcono = false)
        FilaAjuste(PaginaAjustes.CREDITOS.titulo, onClick = { acciones.onAbrir(PaginaAjustes.CREDITOS) })
    }
    if (sinNavegador) {
        ExplicacionAjustes("No hay navegador para abrirlo. El código está en ${TextosAcercaDe.CODIGO}")
    }
}

/** Ajustes › Acerca de › Créditos y licencias: la licencia y los avisos obligatorios de TMDB, Trakt y AniList. */
@Composable
fun ColumnScope.SeccionCreditos() {
    GrupoAjustes {
        Bloque {
            Texto(TextosAcercaDe.LICENCIA, estilo = MaterialTheme.typography.bodyLarge)
            TextosAcercaDe.CREDITOS.forEach { credito ->
                Texto(
                    credito, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        }
    }
}
