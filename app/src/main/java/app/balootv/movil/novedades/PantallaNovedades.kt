package app.balootv.movil.novedades

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.balootv.cerebro.novedades.AlAbrir
import app.balootv.cerebro.novedades.AppNovedades
import app.balootv.cerebro.novedades.Novedad
import app.balootv.cerebro.novedades.Novedades
import app.balootv.cerebro.novedades.ReglaNovedades
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.BuildConfig
import app.balootv.movil.ui.bienvenida.AlmacenBienvenida
import app.balootv.movil.ui.componentes.BOTON_ALTO
import app.balootv.movil.ui.componentes.BOTON_RELLENO_V
import app.balootv.movil.ui.componentes.BotonPrincipal
import app.balootv.movil.ui.tema.LocalCatalogo
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.LocalPaleta
import app.balootv.movil.ui.tema.Texto
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

private val MARGEN_PANTALLA_H = 20.dp
private val MARGEN_PANTALLA_V = 24.dp
private val MARGEN_PASO = 16.dp
private const val RENGLONES_LINEA = 4

/** Una novedad con su imagen ya buscada entre los recursos (0 si no la lleva o no está). */
class PasoNovedad(val novedad: Novedad, val imagen: Int)

@HiltViewModel
class NovedadesViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val almacen: AlmacenNovedades,
    private val bienvenida: AlmacenBienvenida,
) : ViewModel() {
    private val version = BuildConfig.VERSION_NAME
    private val novedades = Novedades.de(AppNovedades.ANDROID, version)

    /** Lo que toca mostrar; vacío mientras se mira y cuando no toca nada. */
    private val _pasos = MutableStateFlow<List<PasoNovedad>>(emptyList())
    val pasos: StateFlow<List<PasoNovedad>> = _pasos.asStateFlow()

    init {
        // Al abrir, y no al llegar al Inicio: en una instalación nueva, para entonces la bienvenida ya está hecha.
        viewModelScope.launch {
            try {
                when (ReglaNovedades.alAbrir(version, almacen.vista(), primerArranque = !bienvenida.hecha.first(), novedades.isNotEmpty())) {
                    AlAbrir.MOSTRAR -> _pasos.value = novedades.map { PasoNovedad(it, recurso(it.imagenes)) }
                    AlAbrir.GUARDAR -> almacen.guardar(version)
                    AlAbrir.NADA -> Unit
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Sin saber qué versión se vio, no se muestra nada.
            }
        }
    }

    @Suppress("DiscouragedApi") // El nombre de la imagen viene de la lista común a las apps, no de un recurso de esta.
    private fun recurso(nombres: List<String>): Int =
        nombres.firstNotNullOfOrNull { n -> context.resources.getIdentifier(n, "drawable", context.packageName).takeIf { it != 0 } } ?: 0

    fun cerrar() {
        _pasos.value = emptyList()
        viewModelScope.launch { runCatching { almacen.guardar(version) } }
    }
}

/**
 * Las novedades de la versión, una vez, al abrir la app ya actualizada: encima de lo que haya, una por paso, con su
 * imagen si la lleva, un título y una línea. Se pasa deslizando o con «Siguiente», la última es «Entendido» y Atrás cierra.
 */
@Composable
fun NovedadesAlAbrir(viewModel: NovedadesViewModel = hiltViewModel()) {
    val pasos by viewModel.pasos.collectAsStateWithLifecycle()
    if (pasos.isEmpty()) return
    Dialog(onDismissRequest = viewModel::cerrar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        PantallaNovedades(pasos, BuildConfig.VERSION_NAME, viewModel::cerrar)
    }
}

@Composable
internal fun PantallaNovedades(pasos: List<PasoNovedad>, version: String, onCerrar: () -> Unit) {
    val pagina = rememberPagerState { pasos.size }
    val ambito = rememberCoroutineScope()
    val forma = RoundedCornerShape(Formas.Tarjeta)
    // La tablet lleva las imágenes anchas (`drawable-sw600dp-nodpi`) y una tarjeta a su medida; el móvil, las estrechas.
    val ancha = LocalConfiguration.current.smallestScreenWidthDp >= 600
    val rotulo = Frases.novedades.cabecera(version)
    val medidor = rememberTextMeasurer()
    val catalogo = LocalCatalogo.current
    val densidad = LocalDensity.current
    val letras = MaterialTheme.typography
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = MARGEN_PANTALLA_H, vertical = MARGEN_PANTALLA_V), contentAlignment = Alignment.Center) {
        // Lo que queda para la imagen, quitando lo demás de la tarjeta medido con la letra que haya (el título más
        // alto, que puede ir en dos renglones, y la línea más alta). La imagen encoge hasta caber y, si no llega (un
        // móvil tumbado), las novedades van solo con texto, como antes.
        val anchoTarjeta = if (pasos.any { it.imagen != 0 }) minOf(maxWidth, if (ancha) 600.dp else 460.dp) else 0.dp
        val anchoImagen = anchoTarjeta - MARGEN_PASO * 2
        val imagen = if (anchoImagen <= 0.dp) null else remember(pasos, rotulo, catalogo, maxHeight, anchoImagen, densidad, letras) {
            with(densidad) {
                val ancho = Constraints(maxWidth = anchoImagen.roundToPx())
                fun alto(texto: String, estilo: TextStyle, renglones: Int = Int.MAX_VALUE) =
                    medidor.measure(texto, estilo, maxLines = renglones, constraints = ancho).size.height.toDp().value
                val boton = letras.labelLarge.copy(fontSize = letras.bodyLarge.fontSize)
                RepartoNovedades.imagen(
                    MedidasNovedades(
                        alto = maxHeight.value, ancho = anchoImagen.value,
                        rotulo = alto(rotulo, letras.labelLarge),
                        titulo = pasos.maxOf { alto(it.novedad.titulo, letras.titleLarge) },
                        // Dos renglones al menos, como se pinta.
                        linea = maxOf(alto("\n", letras.bodyMedium), pasos.maxOf { alto(it.novedad.linea, letras.bodyMedium, RENGLONES_LINEA) }),
                        boton = maxOf(BOTON_ALTO.value, alto(Frases.novedades.entendido, boton) + BOTON_RELLENO_V.value * 2),
                        puntos = pasos.size > 1,
                    ),
                    if (ancha) RepartoNovedades.PROPORCION_TABLET else RepartoNovedades.PROPORCION_MOVIL,
                )
            }
        }
        val hayImagenes = imagen != null
        Column(
            Modifier.widthIn(max = if (ancha && hayImagenes) 600.dp else 460.dp).fillMaxWidth()
                .background(Colores.SuperficieAlta, forma)
                .border(BorderStroke(1.dp, LocalPaleta.current.borde), forma)
                .padding(vertical = RepartoNovedades.MARGEN.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(RepartoNovedades.HUECO.dp),
        ) {
            Texto(rotulo, color = Colores.Texto3, estilo = MaterialTheme.typography.labelLarge)
            HorizontalPager(pagina, Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) { i ->
                val paso = pasos[i]
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = if (hayImagenes) MARGEN_PASO else 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(RepartoNovedades.HUECO_PASO.dp),
                ) {
                    if (imagen != null) {
                        // De adorno para el lector de pantalla: lo que enseña lo dicen el título y la línea.
                        val formaImagen = RoundedCornerShape(Formas.Medio)
                        val marco = Modifier.size(imagen.ancho.dp, imagen.alto.dp)
                        if (paso.imagen != 0) {
                            Image(
                                painterResource(paso.imagen), contentDescription = null, contentScale = ContentScale.Fit,
                                modifier = marco.clip(formaImagen).border(BorderStroke(1.dp, LocalPaleta.current.borde), formaImagen),
                            )
                        } else {
                            Box(marco)
                        }
                        Spacer(Modifier.height(RepartoNovedades.BAJO_IMAGEN.dp))
                    }
                    Texto(paso.novedad.titulo, Modifier.semantics { heading() }, estilo = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                    // Dos líneas al menos, para que el botón no se mueva al pasar de una a otra.
                    androidx.compose.material3.Text(paso.novedad.linea, color = Colores.Texto2, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, minLines = 2, maxLines = RENGLONES_LINEA)
                }
            }
            if (pasos.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    pasos.indices.forEach {
                        Box(Modifier.size(RepartoNovedades.PUNTO.dp).background(if (it == pagina.currentPage) Colores.Texto else Colores.Texto3.copy(alpha = 0.4f), CircleShape))
                    }
                }
            }
            val ultima = pagina.currentPage == pasos.lastIndex
            BotonPrincipal(
                if (ultima) Frases.novedades.entendido else Frases.bienvenida.siguiente,
                { if (ultima) onCerrar() else ambito.launch { pagina.animateScrollToPage(pagina.currentPage + 1) } },
                modifier = Modifier.padding(horizontal = 22.dp).fillMaxWidth(),
            )
        }
    }
}
