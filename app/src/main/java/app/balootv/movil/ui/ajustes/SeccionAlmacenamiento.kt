package app.balootv.movil.ui.ajustes

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.balootv.movil.almacenamiento.Almacenamiento
import app.balootv.movil.almacenamiento.CarpetasApp
import app.balootv.movil.almacenamiento.GrupoAlmacen
import app.balootv.movil.almacenamiento.Ocupacion
import app.balootv.movil.almacenamiento.TextosAlmacenamiento
import app.balootv.movil.descargas.TextosDescargas
import app.balootv.movil.ui.componentes.Esqueleto
import app.balootv.movil.ui.componentes.Icono
import app.balootv.movil.ui.componentes.Iconos
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.LocalPaleta
import app.balootv.movil.ui.tema.Texto
import coil3.SingletonImageLoader
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Named

/** Lo que enseña Almacenamiento: [ocupacion] null mientras se mide la primera vez. */
data class EstadoAlmacenamiento(
    val ocupacion: Ocupacion? = null,
    val vaciando: Boolean = false,
    /** Lo que dijo el último «Vaciar caché». */
    val aviso: String? = null,
)

@HiltViewModel
class AlmacenamientoViewModel @Inject constructor(
    @ApplicationContext private val contexto: Context,
    @Named("descargas") private val descargas: File,
) : ViewModel() {

    private val _estado = MutableStateFlow(EstadoAlmacenamiento())
    val estado: StateFlow<EstadoAlmacenamiento> = _estado.asStateFlow()
    private var midiendo: Job? = null

    private fun carpetas() = CarpetasApp(
        cache = contexto.cacheDir,
        datos = contexto.dataDir,
        descargas = descargas,
        apk = contexto.applicationInfo.sourceDir?.let(::File),
    )

    /** Se mide al entrar en la pantalla (no al abrir Ajustes), fuera del hilo principal. */
    fun medir() {
        if (midiendo?.isActive == true || _estado.value.vaciando) return
        midiendo = viewModelScope.launch {
            val o = withContext(Dispatchers.IO) { Almacenamiento.medir(carpetas()) }
            _estado.value = _estado.value.copy(ocupacion = o)
        }
    }

    /** Vacía imágenes, catálogo y subtítulos; nada de cuentas, fuentes, ajustes ni descargas. Después, mide otra vez. */
    fun vaciarCache() {
        if (_estado.value.vaciando) return
        _estado.value = _estado.value.copy(vaciando = true, aviso = null)
        viewModelScope.launch {
            val (liberado, o) = withContext(Dispatchers.IO) {
                val c = carpetas()
                // Antes de nada: Coil ya borra las imágenes al vaciar la suya, y contarían como no liberadas.
                val antes = Almacenamiento.medir(c).cache
                // Las imágenes, por Coil: así su caché sabe que está vacía (también la de memoria).
                runCatching {
                    val coil = SingletonImageLoader.get(contexto)
                    coil.memoryCache?.clear()
                    coil.diskCache?.clear()
                }
                Almacenamiento.vaciarCache(c)
                val despues = Almacenamiento.medir(c)
                (antes - despues.cache).coerceAtLeast(0L) to despues
            }
            _estado.value = EstadoAlmacenamiento(ocupacion = o, vaciando = false, aviso = TextosAlmacenamiento.liberado(liberado))
        }
    }
}

/**
 * Ajustes › Almacenamiento: cuánto ocupa BalooTV en el aparato y en qué, con una barra y una fila por
 * grupo, y «Vaciar caché» (dos toques). Las descargas se borran desde su pestaña; aquí solo su tamaño y el acceso.
 */
@Composable
fun ColumnScope.SeccionAlmacenamiento(acciones: AccionesAjustes, viewModel: AlmacenamientoViewModel = hiltViewModel()) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.medir() }
    val o = estado.ocupacion

    Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (o == null) {
            Esqueleto(RoundedCornerShape(Formas.Marca), Modifier.width(140.dp).height(36.dp))
            Esqueleto(Formas.Pildora, Modifier.fillMaxWidth().height(12.dp))
        } else {
            Column {
                Texto(
                    TextosDescargas.tamano(o.total), estilo = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.semantics { heading() },
                )
                Texto("ocupa BalooTV en este dispositivo", color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
            }
            BarraOcupacion(o)
        }
    }

    GrupoAjustes {
        GrupoAlmacen.entries.forEachIndexed { i, g ->
            if (i > 0) SeparadorAjustes()
            val tamano: @Composable () -> Unit = {
                if (o == null) {
                    Esqueleto(RoundedCornerShape(Formas.Marca), Modifier.width(56.dp).height(16.dp))
                } else {
                    Texto(TextosDescargas.tamano(o.de(g)), color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
                }
            }
            if (g == GrupoAlmacen.DESCARGAS) {
                FilaAjuste(
                    g.titulo, g.detalle, onClick = acciones.onDescargas, valorArriba = true,
                    final = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            tamano()
                            Icono(Iconos.Ir, null, color = Colores.Texto3)
                        }
                    },
                    inicio = { Punto(colorGrupo(g)) },
                )
            } else {
                FilaAjuste(g.titulo, g.detalle, final = tamano, inicio = { Punto(colorGrupo(g)) }, valorArriba = true)
            }
        }
    }

    if (o != null) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (TextosAlmacenamiento.hayCache(o) && !estado.vaciando) {
                DosToques(TextosAlmacenamiento.boton(o), "Toca otra vez para vaciar", viewModel::vaciarCache, Modifier.fillMaxWidth())
            }
            val frase = when {
                estado.vaciando -> "Vaciando la caché…"
                estado.aviso != null -> estado.aviso
                !TextosAlmacenamiento.hayCache(o) -> "La caché está vacía."
                else -> null
            }
            frase?.let { Texto(it, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 4.dp)) }
            Texto(
                "La caché son imágenes, datos del catálogo y subtítulos, que se descargan de nuevo cuando hace falta. " +
                    "Vaciarla no toca tu cuenta, tus fuentes, tus ajustes ni tus descargas.",
                color = Colores.Texto3, estilo = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

/** El tono de cada grupo en la barra y en su punto: blanco a distintas opacidades, sin colores nuevos. */
@Composable
private fun colorGrupo(g: GrupoAlmacen): Color {
    val base = LocalPaleta.current.elegido
    return when (g) {
        GrupoAlmacen.DESCARGAS -> base.copy(alpha = 0.92f)
        GrupoAlmacen.IMAGENES -> base.copy(alpha = 0.72f)
        GrupoAlmacen.CATALOGO -> base.copy(alpha = 0.54f)
        GrupoAlmacen.SUBTITULOS -> base.copy(alpha = 0.40f)
        GrupoAlmacen.APP -> base.copy(alpha = 0.28f)
    }
}

@Composable
private fun Punto(color: Color) {
    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
    }
}

/** Una barra en píldora con un tramo por grupo (lo leen las filas de debajo: el lector de pantalla la salta). */
@Composable
private fun BarraOcupacion(o: Ocupacion) {
    val partes = Almacenamiento.proporciones(o)
    Row(
        Modifier.fillMaxWidth().height(12.dp).clip(Formas.Pildora).background(Colores.Translucido).clearAndSetSemantics { },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        partes.forEach { (g, p) -> Box(Modifier.weight(p).height(12.dp).background(colorGrupo(g))) }
    }
}
