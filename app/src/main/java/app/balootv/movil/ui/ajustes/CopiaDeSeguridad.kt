package app.balootv.movil.ui.ajustes

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.balootv.cerebro.ajustes.ConfiguracionAvanzada
import app.balootv.cerebro.ajustes.CopiaDeAjustes
import app.balootv.cerebro.ajustes.ResultadoDeCopia
import app.balootv.cerebro.fuentes.AlmacenListaNegra
import app.balootv.cerebro.fuentes.ListaNegraFuentes
import app.balootv.cerebro.textos.Escrito
import app.balootv.movil.preferencias.AlmacenPreferencias
import app.balootv.movil.reproductor.AlmacenFuentes
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Guardar y cargar la copia de seguridad ([CopiaDeAjustes]) en el fichero que elija la persona. */
@HiltViewModel
class CopiaViewModel @Inject constructor(
    @ApplicationContext private val contexto: Context,
    private val preferencias: AlmacenPreferencias,
    private val listaNegra: AlmacenListaNegra,
    private val fuentes: AlmacenFuentes,
) : ViewModel() {

    private val _aviso = MutableStateFlow<Escrito?>(null)
    val aviso: StateFlow<Escrito?> = _aviso.asStateFlow()

    fun decir(r: ResultadoDeCopia) { _aviso.value = Escrito { r.texto } }

    /** [uri]: el fichero elegido; null si se ha cancelado. */
    fun guardar(uri: Uri?) = hacer(uri, siFalla = ResultadoDeCopia.SIN_GUARDAR) {
        val texto = CopiaDeAjustes.escribir(preferencias.preferencias.first().preguntarSiempre, preferencias.idiomas.first(), ListaNegraFuentes.todos())
        contexto.contentResolver.openOutputStream(it, "wt")!!.use { salida -> salida.write(texto.toByteArray()) }
        ResultadoDeCopia.GUARDADA
    }

    fun cargar(uri: Uri?) = hacer(uri, siFalla = ResultadoDeCopia.SIN_CARGAR) {
        val bytes = contexto.contentResolver.openInputStream(it)!!.use { entrada -> entrada.leerHasta(CopiaDeAjustes.TOPE_BYTES) }
        val copia = bytes?.let { b -> CopiaDeAjustes.leer(String(b)) } ?: return@hacer ResultadoDeCopia.NO_VALE
        listaNegra.reemplazar(copia.enlaces)
        val falta = preferencias.cargar(copia, conFuentes = fuentes.actuales().isNotEmpty())
        if (falta) ResultadoDeCopia.CARGADA_SIN_ESE_AUDIO else ResultadoDeCopia.CARGADA
    }

    private fun hacer(uri: Uri?, siFalla: ResultadoDeCopia, que: suspend (Uri) -> ResultadoDeCopia) {
        _aviso.value = null
        uri ?: return
        viewModelScope.launch {
            decir(
                try {
                    withContext(Dispatchers.IO) { que(uri) }
                } catch (c: CancellationException) {
                    throw c
                } catch (_: Exception) {
                    siFalla
                },
            )
        }
    }

    /** Null si hay más de [tope], que entonces no es una copia. */
    private fun java.io.InputStream.leerHasta(tope: Int): ByteArray? {
        val salida = java.io.ByteArrayOutputStream()
        val trozo = ByteArray(8192)
        while (true) {
            val n = read(trozo)
            if (n < 0) return salida.toByteArray()
            salida.write(trozo, 0, n)
            if (salida.size() > tope) return null
        }
    }
}

/** El último grupo de Configuración avanzada. El fichero se elige en el selector del sistema, que no pide ningún permiso. */
@Composable
internal fun ColumnScope.CopiaDeSeguridad(viewModel: CopiaViewModel = hiltViewModel()) {
    val aviso by viewModel.aviso.collectAsStateWithLifecycle()
    val guardar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json"), viewModel::guardar)
    val cargar = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), viewModel::cargar)
    GrupoAjustes(ConfiguracionAvanzada.Grupo.COPIA.titulo) {
        // Algún aparato no trae selector de ficheros.
        FilaAjuste(
            ConfiguracionAvanzada.GUARDAR_COPIA, ConfiguracionAvanzada.AYUDA_GUARDAR_COPIA, final = null, lineasResumen = 8,
            onClick = { runCatching { guardar.launch(CopiaDeAjustes.NOMBRE) }.onFailure { viewModel.decir(ResultadoDeCopia.SIN_GUARDAR) } },
        )
        SeparadorAjustes(conIcono = false)
        FilaAjuste(
            ConfiguracionAvanzada.CARGAR_COPIA, ConfiguracionAvanzada.AYUDA_CARGAR_COPIA, final = null, lineasResumen = 8,
            onClick = { runCatching { cargar.launch(TIPOS) }.onFailure { viewModel.decir(ResultadoDeCopia.SIN_CARGAR) } },
        )
    }
    // Es lo último de la página, así que nace fuera de la pantalla o debajo de la barra del sistema.
    val aLaVista = remember { BringIntoViewRequester() }
    val abajo = with(LocalDensity.current) { 88.dp.toPx() }
    LaunchedEffect(aviso) { if (aviso != null) aLaVista.bringIntoView(Rect(0f, 0f, 1f, abajo)) }
    Box(Modifier.bringIntoViewRequester(aLaVista)) { Aviso(aviso?.texto) }
}

/** Un .json bajado de un correo o de la nube no siempre llega como tal. */
private val TIPOS = arrayOf("application/json", "text/*", "application/octet-stream")
