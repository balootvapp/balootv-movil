package app.balootv.movil.ui.ficha

import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.FilledTonalIconButton
import app.balootv.movil.descargas.Descarga
import app.balootv.movil.ui.componentes.BotonDescarga
import app.balootv.movil.ui.componentes.BotonSecundario
import app.balootv.movil.ui.componentes.translucido
import androidx.compose.material3.MaterialTheme
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import app.balootv.movil.dominio.EpisodioTele
import app.balootv.movil.ui.componentes.Barrita
import app.balootv.movil.ui.componentes.Esqueleto
import app.balootv.movil.ui.componentes.Icono
import app.balootv.movil.ui.componentes.Iconos
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.Movimiento
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Texto
import java.time.Instant
import java.time.LocalDate

/**
 * «Episodios» en la ficha de una serie: el desplegable de temporadas y los episodios de la elegida, como en
 * la tele. Tocar uno lo elige (borde blanco y ✓) y «Reproducir», arriba, pone ese; tocarlo otra vez lo suelta.
 */
@Composable
fun SeccionEpisodios(
    estado: EstadoEpisodios,
    onTemporada: (Int) -> Unit,
    onEpisodio: (EpisodioTele) -> Unit,
    onReintentar: () -> Unit,
    onReproducir: ((EpisodioTele) -> Unit)? = null,
    descargaDe: (EpisodioTele) -> Descarga? = { null },
    onDescargar: ((EpisodioTele) -> Unit)? = null,
    onVerDescarga: (Descarga) -> Unit = {},
    onDescargarTemporada: ((List<EpisodioTele>) -> Unit)? = null,
) {
    when (estado.carga) {
        CargaEpisodios.NADA -> return
        CargaEpisodios.CARGANDO -> Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Texto("Episodios", estilo = MaterialTheme.typography.titleMedium)
            repeat(3) { Esqueleto(RoundedCornerShape(Formas.Pequeno), Modifier.fillMaxWidth().height(ALTO_FILA)) }
        }
        CargaEpisodios.ERROR -> Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Texto("Episodios", estilo = MaterialTheme.typography.titleMedium)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Formas.Pequeno))
                    .translucido(RoundedCornerShape(Formas.Pequeno), conTexto = true)
                    .clickable(role = Role.Button, onClick = onReintentar).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Texto(
                    "No se han podido leer los episodios.",
                    color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                )
                Texto("Reintentar", estilo = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
        }
        CargaEpisodios.LISTO -> Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            var abierto by remember { mutableStateOf(false) }
            var cerradoEn by remember { mutableLongStateOf(0L) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Texto("Episodios", estilo = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (estado.temporadas.size > 1) {
                    Box {
                        Desplegable(estado.temporada, estado.anios, abierto) {
                            if (SystemClock.uptimeMillis() - cerradoEn > REBOTE_MS) abierto = !abierto
                        }
                        // Por encima de los episodios, sin moverlos; al elegir, la lista se cambia debajo.
                        val cerrar = {
                            abierto = false
                            cerradoEn = SystemClock.uptimeMillis()
                        }
                        Temporadas(abierto, estado.temporada, estado.temporadas, estado.anios, onCerrar = cerrar) { t ->
                            abierto = false
                            if (t != estado.temporada) onTemporada(t)
                        }
                    }
                } else {
                    estado.temporada?.let { Texto(nombreTemporada(it, estado.anios), color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium) }
                }
            }
            val hoy = remember { LocalDate.now() }
            estado.episodios.forEach { episodio ->
                FilaEpisodio(
                    episodio,
                    elegido = estado.elegido?.let { it.temporada == episodio.temporada && it.numero == episodio.numero } == true,
                    pie = pieEpisodio(episodio, hoy),
                    progreso = estado.progreso?.takeIf { estado.enCurso == episodio.temporada to episodio.numero },
                    visto = episodio.temporada to episodio.numero in estado.vistos,
                    onClick = { onEpisodio(episodio) },
                    onReproducir = onReproducir?.let { f -> { f(episodio) } },
                    descarga = descargaDe(episodio),
                    onDescargar = onDescargar?.let { f -> { f(episodio) } },
                    onVerDescarga = onVerDescarga,
                )
            }
            // La temporada entera: lo ya emitido que aún no está descargado ni en cola.
            val ahora = remember { Instant.now() }
            val faltan = estado.episodios.filter { e -> (e.emision == null || !e.emision.isAfter(ahora)) && descargaDe(e) == null }
            if (onDescargarTemporada != null && faltan.size > 1) {
                BotonSecundario(
                    "Descargar la temporada", onClick = { onDescargarTemporada(faltan) },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp), icono = Iconos.Descargas,
                    pie = "${faltan.size} episodios",
                )
            }
        }
    }
}

/** «Temporada 2 · 2021 ⌄»: al tocarlo se abren debajo las demás ([Temporadas]). */
@Composable
private fun Desplegable(temporada: Int?, anios: Map<Int, String>, abierto: Boolean, onClick: () -> Unit) {
    val giro by animateFloatAsState(if (abierto) 180f else 0f, Movimiento.transicion(), label = "giro")
    Row(
        Modifier.clip(Formas.Pildora).translucido(Formas.Pildora)
            .clickable(role = Role.DropdownList, onClick = onClick)
            .heightIn(min = ALTO_DESPLEGABLE).padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Texto(temporada?.let { nombreTemporada(it, anios) } ?: "Temporada", estilo = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        Icono(Iconos.Desplegar, if (abierto) "Cerrar temporadas" else "Elegir temporada", Modifier.rotate(giro), tamano = 20.dp)
    }
}

/**
 * Las temporadas en su tarjeta, flotando bajo el desplegable y alineadas a su derecha; elegir una o tocar fuera lo
 * cierra. Se funde y se despliega en 200 ms, y se queda hasta acabar de irse.
 */
@Composable
private fun Temporadas(
    abierto: Boolean,
    temporada: Int?,
    temporadas: List<Int>,
    anios: Map<Int, String>,
    onCerrar: () -> Unit,
    onElegir: (Int) -> Unit,
) {
    val visible = remember { MutableTransitionState(false) }
    visible.targetState = abierto
    if (!visible.currentState && !visible.targetState) return
    val bajo = with(LocalDensity.current) { (ALTO_DESPLEGABLE + 6.dp).roundToPx() }
    Popup(
        alignment = Alignment.TopEnd,
        offset = IntOffset(0, bajo),
        onDismissRequest = onCerrar,
        properties = PopupProperties(focusable = true),
    ) {
        AnimatedVisibility(
            visibleState = visible,
            enter = fadeIn(Movimiento.transicion()) + expandVertically(Movimiento.transicion()),
            exit = fadeOut(Movimiento.transicion()) + shrinkVertically(Movimiento.transicion()),
        ) {
            // Con muchas temporadas (hay series con casi cuarenta) la lista se desplaza y abre con la elegida a la vista: antes se
            // cortaba en la pantalla y no se llegaba a las últimas.
            val lista = rememberLazyListState(initialFirstVisibleItemIndex = (temporadas.indexOf(temporada) - 2).coerceAtLeast(0))
            LazyColumn(
                Modifier.width(220.dp).heightIn(max = ALTO_LISTA_TEMPORADAS).clip(RoundedCornerShape(Formas.Pequeno))
                    .background(Colores.Superficie).translucido(RoundedCornerShape(Formas.Pequeno)),
                state = lista,
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                items(temporadas, key = { it }) { t ->
                    val esta = t == temporada
                    Row(
                        Modifier.fillMaxWidth().semantics { selected = esta }
                            .clickable(role = Role.Button) { onElegir(t) }
                            .heightIn(min = 44.dp).padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Texto(
                            nombreTemporada(t, anios), modifier = Modifier.weight(1f), estilo = MaterialTheme.typography.bodyLarge,
                            color = if (esta) Colores.Elegido else Colores.Texto2,
                            fontWeight = if (esta) FontWeight.SemiBold else FontWeight.Medium,
                        )
                        if (esta) Icono(Iconos.Hecho, null, color = Colores.Elegido, tamano = 18.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun FilaEpisodio(
    episodio: EpisodioTele,
    elegido: Boolean,
    pie: PieEpisodio?,
    progreso: Float?,
    visto: Boolean,
    onClick: () -> Unit,
    onReproducir: (() -> Unit)? = null,
    descarga: Descarga? = null,
    onDescargar: (() -> Unit)? = null,
    onVerDescarga: (Descarga) -> Unit = {},
) {
    val forma = RoundedCornerShape(Formas.Pequeno)
    Row(
        Modifier.fillMaxWidth().clip(forma).translucido(forma, conTexto = true)
            .then(if (elegido) Modifier.border(1.5.dp, Colores.Elegido, forma) else Modifier)
            .semantics { selected = elegido }
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = ALTO_FILA).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Texto(
            episodio.numero.toString(), modifier = Modifier.width(24.dp), estilo = MaterialTheme.typography.bodyLarge,
            color = if (elegido) Colores.Elegido else Colores.Texto3, fontWeight = FontWeight.SemiBold,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Texto(
                episodio.nombre ?: "Episodio ${episodio.numero}", estilo = MaterialTheme.typography.bodyLarge, maxLines = 2,
                overflow = TextOverflow.Ellipsis, color = if (elegido) Colores.Elegido else Colores.Texto,
                fontWeight = if (elegido) FontWeight.SemiBold else FontWeight.Medium,
            )
            // Sin emitir, el calendario delante del día; visto, el ✓ detrás («Episodio 1 · ✓» en la tele); a medias, la
            // barra debajo, como en la tele.
            if (pie != null || visto) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (pie?.sale == true) Icono(Iconos.Sale, "Sale el", color = Colores.Texto2, tamano = 16.dp)
                    pie?.let { Texto(it.texto, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium) }
                    if (visto) Icono(Iconos.Hecho, "Visto", color = Colores.Texto2, tamano = 16.dp)
                }
            }
            progreso?.let { Barrita(it, Modifier.padding(top = 4.dp).semantics { contentDescription = "A medias" }, ancho = 64.dp) }
        }
        if (elegido) Icono(Iconos.Hecho, "Elegido", color = Colores.Elegido, tamano = 20.dp)
        // Reproducir este episodio en el móvil, sin pasar por el botón de arriba.
        onDescargar?.let {
            BotonDescarga(descarga, episodio.etiqueta, it, { descarga?.let(onVerDescarga) })
        }
        onReproducir?.let {
            FilledTonalIconButton(onClick = it, modifier = Modifier.size(40.dp)) {
                Icono(Iconos.Reproducir, "Reproducir ${episodio.etiqueta}", color = LocalContentColor.current, tamano = 22.dp)
            }
        }
    }
}

private val ALTO_FILA = 60.dp
private val ALTO_DESPLEGABLE = 40.dp
/** Siete temporadas y media (de 44 dp) a la vista: la media dice que hay más debajo. */
private val ALTO_LISTA_TEMPORADAS = 338.dp

/** Tocar la píldora con las temporadas abiertas las cierra (toque fuera) y no debe volver a abrirlas. */
private const val REBOTE_MS = 300L

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10)
@Composable
private fun VistaEpisodios() = TemaBalooTV {
    val episodios = listOf(
        EpisodioTele(2, 6, "La visita", 24, Instant.parse("2025-08-07T00:00:00Z")),
        EpisodioTele(2, 7, "Rainy Afternoon", 24, Instant.parse("2025-08-14T00:00:00Z")),
        EpisodioTele(2, 8, "¡Ánimo, Haru!"),
    )
    Column(Modifier.padding(18.dp)) {
        SeccionEpisodios(
            EstadoEpisodios(
                CargaEpisodios.LISTO, listOf(1, 2, 3), mapOf(1 to "2024", 2 to "2025"), 2, episodios,
                elegido = episodios[1], enCurso = 2 to 7, progreso = 0.4f, vistos = setOf(2 to 6),
            ),
            {}, {}, {},
        )
    }
}
