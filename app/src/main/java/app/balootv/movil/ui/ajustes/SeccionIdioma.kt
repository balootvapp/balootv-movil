package app.balootv.movil.ui.ajustes

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.balootv.cerebro.idioma.IdiomaAplicacion
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.idioma.IdiomasEnUso
import app.balootv.cerebro.idioma.IdiomasGuardados
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.preferencias.AlmacenPreferencias
import app.balootv.movil.reproductor.AlmacenFuentes
import app.balootv.movil.ui.tema.Texto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Los dos idiomas, para su página de Ajustes y para los primeros pasos. Lo elegido se guarda, y `BalooTVMovil` lo pone en uso al cambiar. */
@HiltViewModel
class IdiomaViewModel @Inject constructor(
    private val almacen: AlmacenPreferencias,
    private val fuentes: AlmacenFuentes,
) : ViewModel() {

    /** Null mientras se lee. */
    val guardados: StateFlow<IdiomasGuardados?> = almacen.idiomas.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _aviso = MutableStateFlow<Escrito?>(null)
    val aviso: StateFlow<Escrito?> = _aviso.asStateFlow()

    private val conFuentes: Boolean get() = fuentes.actuales().isNotEmpty()

    fun aplicacion(i: IdiomaAplicacion) {
        olvidarAviso()
        viewModelScope.launch { almacen.idiomaAplicacion(i) }
    }

    fun contenido(c: IdiomaContenido) {
        if (guardados.value?.let { it.contenido != null && it.delContenido == c } == true) return
        olvidarAviso()
        viewModelScope.launch { if (almacen.idiomaContenido(c, conFuentes)) _aviso.value = Escrito { Frases.ajustes.fuentesSinEseAudio } }
    }

    /** En los primeros pasos de una app [nueva], seguir o saltar sin tocar nada se queda con el contenido señalado. */
    fun aceptarSenalado(nueva: Boolean) {
        val g = guardados.value ?: return
        if (nueva && g.contenido == null) contenido(g.contenidoSenalado(nueva = true))
    }

    fun olvidarAviso() {
        _aviso.value = null
    }
}

/**
 * Ajustes › Idioma: el de la aplicación y el del contenido, cada uno por separado, con lo que cambia debajo. Se nota al momento. Si las
 * fuentes puestas pueden no tener ese audio, se dice debajo, una vez por idioma.
 */
@Composable
fun ColumnScope.SeccionIdioma(viewModel: IdiomaViewModel = hiltViewModel()) {
    val idiomas by IdiomasEnUso.flujo.collectAsStateWithLifecycle()
    val aviso by viewModel.aviso.collectAsStateWithLifecycle()
    DisposableEffect(Unit) { onDispose(viewModel::olvidarAviso) }
    val t = Frases.ajustes
    val original = idiomas.contenido == IdiomaContenido.VERSION_ORIGINAL
    ExplicacionAjustes(t.explicaIdioma)
    // A la derecha, el nombre corto, porque el entero no cabe en un móvil estrecho ni con el texto en Muy grande. En el menú, entero.
    GrupoAjustes {
        FilaConMenu(
            t.idiomaDeLaAplicacion, t.idiomaEnCorto(idiomas.aplicacion), null, IdiomaAplicacion.entries.map(t::nombreIdioma), idiomas.aplicacion.ordinal,
            { viewModel.aplicacion(IdiomaAplicacion.entries[it]) }, ayuda = if (original) t.queCambiaLaAplicacionEnOriginal else t.queCambiaLaAplicacion,
        )
        SeparadorAjustes(conIcono = false)
        FilaConMenu(
            t.comoVerElContenido, t.contenidoEnCorto(idiomas.contenido), null, IdiomaContenido.entries.map(t::nombreDelContenido), idiomas.contenido.ordinal,
            { viewModel.contenido(IdiomaContenido.entries[it]) }, ayuda = t.queCambiaElContenido,
        )
    }
    Aviso(aviso?.texto)
}

/** Las opciones de un paso de la bienvenida, todas a la vista, con la elegida marcada. Cada fila entera se toca. */
@Composable
fun OpcionesDeIdioma(opciones: List<String>, elegida: Int, onElegir: (Int) -> Unit) {
    GrupoAjustes(modifier = Modifier.selectableGroup()) {
        opciones.forEachIndexed { i, texto ->
            if (i > 0) SeparadorAjustes(conIcono = false)
            Row(
                Modifier.fillMaxWidth().selectable(selected = i == elegida, role = Role.RadioButton) { onElegir(i) }
                    .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                RadioButton(selected = i == elegida, onClick = null)
                Texto(texto, estilo = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            }
        }
    }
}
