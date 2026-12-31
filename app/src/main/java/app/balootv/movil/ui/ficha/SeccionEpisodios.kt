package app.balootv.movil.ui.ficha

import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.platform.LocalConfiguration
import app.balootv.cerebro.catalogo.OpcionEpisodio
import app.balootv.movil.ui.componentes.DialogoConfirmar
import app.balootv.movil.ui.componentes.Hoja
import app.balootv.movil.ui.componentes.Pregunta
import app.balootv.cerebro.textos.Frases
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import app.balootv.movil.ui.componentes.imagenSinVer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.graphics.Color
import coil3.compose.AsyncImage
import app.balootv.movil.ui.componentes.Iconos
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.Movimiento
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Texto
import app.balootv.movil.ui.tema.TextoSinPartir
import app.balootv.cerebro.idioma.RegionEnUso
import java.time.Instant
import java.time.LocalDate

/**
 * «Episodios» en la ficha de una serie: el desplegable de temporadas y los episodios de la elegida, como en
 * la tele. Tocar uno lo elige (borde blanco y ✓) y «Reproducir», arriba, pone ese; tocarlo otra vez lo suelta.
 */
@OptIn(ExperimentalLayoutApi::class)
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
    onMarcar: ((EpisodioTele, OpcionEpisodio) -> Unit)? = null,
) {
    var menu by remember { mutableStateOf<MenuEpisodio?>(null) }
    if (onMarcar != null) HojaEpisodio(menu, estado.conCuenta, onCerrar = { menu = null }, onMarcar)
    when (estado.carga) {
        CargaEpisodios.NADA -> return
        CargaEpisodios.CARGANDO -> Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Texto(Frases.reproductor.episodios, estilo = MaterialTheme.typography.titleMedium)
            repeat(3) { Esqueleto(RoundedCornerShape(Formas.Pequeno), Modifier.fillMaxWidth().height(ALTO_FILA)) }
        }
        CargaEpisodios.ERROR -> Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Texto(Frases.reproductor.episodios, estilo = MaterialTheme.typography.titleMedium)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Formas.Pequeno))
                    .translucido(RoundedCornerShape(Formas.Pequeno), conTexto = true)
                    .clickable(role = Role.Button, onClick = onReintentar).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Texto(
                    Frases.ficha.sinLeerEpisodios,
                    color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                )
                Texto(Frases.cuentas.reintentar, estilo = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
        }
        CargaEpisodios.LISTO -> Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            var abierto by remember { mutableStateOf(false) }
            var cerradoEn by remember { mutableLongStateOf(0L) }
            // El rótulo y la temporada, uno a cada lado; con la letra tan grande que no caben juntos, la temporada baja y el rótulo no se parte.
            FlowRow(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Texto(Frases.reproductor.episodios, estilo = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(end = 12.dp))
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
            val hoy = remember { LocalDate.now(RegionEnUso.actual.zona) }
            estado.episodios.forEach { episodio ->
                val conMenu = onMarcar != null && opcionesDelEpisodio(estado, episodio, Instant.now()).isNotEmpty()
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
                    onMenu = if (conMenu) ({ menu = MenuEpisodio(episodio, opcionesDelEpisodio(estado, episodio, Instant.now())) }) else null,
                )
            }
            // La temporada entera: lo ya emitido que aún no está descargado ni en cola.
            val ahora = remember { Instant.now() }
            val faltan = estado.episodios.filter { e -> (e.emision == null || !e.emision.isAfter(ahora)) && descargaDe(e) == null }
            if (onDescargarTemporada != null && faltan.size > 1) {
                BotonSecundario(
                    Frases.descargas.laTemporada, onClick = { onDescargarTemporada(faltan) },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp), icono = Iconos.Descargas,
                    pie = Frases.ficha.episodios(faltan.size),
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
        Texto(temporada?.let { nombreTemporada(it, anios) } ?: Frases.ficha.temporada, estilo = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        Icono(Iconos.Desplegar, if (abierto) Frases.ficha.cerrarTemporadas else Frases.ficha.elegirTemporada, Modifier.rotate(giro), tamano = 20.dp)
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

/** El menú abierto de un episodio, con lo que ofrecía al abrirlo: si la cuenta contesta mientras tanto, los botones no cambian bajo el dedo. */
private data class MenuEpisodio(val episodio: EpisodioTele, val opciones: List<OpcionEpisodio>)

/** La hoja de la pulsación larga (y del «⋯») de un episodio. Lo de la temporada entera pregunta antes; la hoja sigue abierta hasta que se responde. */
@Composable
private fun HojaEpisodio(menu: MenuEpisodio?, conCuenta: Boolean, onCerrar: () -> Unit, onMarcar: (EpisodioTele, OpcionEpisodio) -> Unit) {
    var preguntando by remember { mutableStateOf<Pair<MenuEpisodio, OpcionEpisodio>?>(null) }
    Hoja(visible = menu != null, onCerrar = onCerrar) {
        // Mientras baja al cerrarse sigue enseñando el último.
        var ultimo by remember { mutableStateOf(menu) }
        if (menu != null) ultimo = menu
        ultimo?.let { m ->
            ContenidoMenuEpisodio(m.episodio, m.opciones) { opcion ->
                if (opcion.deTemporada) preguntando = m to opcion
                else {
                    onMarcar(m.episodio, opcion)
                    onCerrar()
                }
            }
        }
    }
    preguntando?.let { (m, opcion) ->
        DialogoConfirmar(
            preguntaTemporada(opcion, m.episodio.temporada, conCuenta),
            onSi = {
                preguntando = null
                onMarcar(m.episodio, opcion)
                onCerrar()
            },
            onNo = { preguntando = null },
        )
    }
}

@Composable
internal fun ContenidoMenuEpisodio(episodio: EpisodioTele, opciones: List<OpcionEpisodio>, onElegir: (OpcionEpisodio) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Texto(episodio.nombre ?: Frases.ficha.episodio(episodio.numero), estilo = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Texto(episodio.etiqueta, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            opciones.forEach { BotonSecundario(it.texto, { onElegir(it) }, Modifier.fillMaxWidth()) }
        }
    }
}

private fun preguntaTemporada(opcion: OpcionEpisodio, temporada: Int, conCuenta: Boolean): Pregunta = with(Frases.acciones) {
    if (opcion == OpcionEpisodio.MARCAR_TEMPORADA) Pregunta(marcarTemporadaVista(temporada), seMarcanSusEpisodios(conCuenta), marcar)
    else Pregunta(quitarTemporadaDeLoVisto(temporada), seBorraLoVistoDeLaTemporada(conCuenta), Frases.ajustes.quitar)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FilaEpisodio(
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
    /** El menú del episodio: pulsación larga y el «⋯». Null si no hay nada que marcar. */
    onMenu: (() -> Unit)? = null,
) {
    val forma = RoundedCornerShape(Formas.Pequeno)
    Row(
        Modifier.fillMaxWidth().clip(forma).translucido(forma, conTexto = true)
            .then(if (elegido) Modifier.border(1.5.dp, Colores.Elegido, forma) else Modifier)
            .semantics { selected = elegido }
            .combinedClickable(
                role = Role.Button, onClick = onClick,
                onLongClickLabel = onMenu?.let { Frases.acciones.opcionesDeEpisodio(episodio.etiqueta) }, onLongClick = onMenu,
            )
            .heightIn(min = ALTO_FILA).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val escena = episodio.imagen
        if (escena == null) {
            Texto(
                episodio.numero.toString(), modifier = Modifier.width(24.dp), estilo = MaterialTheme.typography.bodyLarge,
                color = if (elegido) Colores.Elegido else Colores.Texto3, fontWeight = FontWeight.SemiBold,
            )
        } else {
            // La escena del episodio con su número encima, para no quitarle sitio al nombre; sin ver ni empezar,
            // difuminada para no destripar nada (se apaga en Ajustes).
            Box(Modifier.width(ANCHO_ESCENA).aspectRatio(16f / 9f).clip(RoundedCornerShape(Formas.Marca)).background(Colores.SuperficieAlta)) {
                AsyncImage(
                    imagenSinVer(escena, sinVer = !visto && progreso == null), contentDescription = null,
                    contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize(),
                )
                Texto(
                    episodio.numero.toString(), estilo = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                    color = if (elegido) Colores.Elegido else Colores.Texto,
                    modifier = Modifier.align(Alignment.BottomStart).padding(3.dp)
                        .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(Formas.Marca)).padding(horizontal = 5.dp, vertical = 1.dp),
                )
                // El ✓ del elegido, en la esquina de la escena: al lado del nombre le quitaba ancho, y al elegir el episodio
                // la fecha y los minutos se partían en dos renglones.
                if (elegido) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(3.dp)
                            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(Formas.Marca)).padding(1.dp),
                    ) { Icono(Iconos.Hecho, Frases.navegacion.elegido, color = Colores.Elegido, tamano = 16.dp) }
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // Con la escena y los dos botones, en un móvil estrecho al nombre le quedan unos 110 dp: tres renglones. Si una
            // palabra no cabe en ese ancho (en Muy grande, «Imperdonable»), encoge la letra en vez de partirse por una letra.
            TextoSinPartir(
                episodio.nombre ?: Frases.ficha.episodio(episodio.numero), estilo = MaterialTheme.typography.bodyLarge, maxLines = if (escena != null) 3 else 2,
                color = if (elegido) Colores.Elegido else Colores.Texto,
                fontWeight = if (elegido) FontWeight.SemiBold else FontWeight.Medium,
            )
            // Sin emitir, el calendario delante del día; visto, el ✓ detrás («Episodio 1 · ✓» en la tele); a medias, la
            // barra debajo, como en la tele.
            if (pie != null || visto) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (pie?.sale == true) Icono(Iconos.Sale, Frases.ficha.saleEl, color = Colores.Texto2, tamano = 16.dp)
                    // El ✓ va dentro del pie, detrás de su último renglón: al lado, en Muy grande le quitaba el sitio a la fecha.
                    val hecho: (@Composable () -> Unit)? = if (visto) ({ Icono(Iconos.Hecho, Frases.ficha.visto, color = Colores.Texto2, tamano = 16.dp) }) else null
                    if (pie != null) PieEnTrozos(pie, Modifier.weight(1f, fill = false), cola = hecho) else hecho?.invoke()
                }
            }
            progreso?.let { Barrita(it, Modifier.padding(top = 4.dp).semantics { contentDescription = Frases.ficha.aMedias }, ancho = 64.dp) }
        }
        if (elegido && escena == null) Icono(Iconos.Hecho, Frases.navegacion.elegido, color = Colores.Elegido, tamano = 20.dp)
        // Los botones, juntos: lo que se ahorra de hueco es para el nombre. En un móvil el «⋯» baja al segundo renglón.
        val porRenglon = if (LocalConfiguration.current.screenWidthDp >= ANCHO_TRES_BOTONES) 3 else 2
        FlowRow(
            itemVerticalAlignment = Alignment.CenterVertically, maxItemsInEachRow = porRenglon,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            onDescargar?.let {
                BotonDescarga(descarga, episodio.etiqueta, it, { descarga?.let(onVerDescarga) })
            }
            // Reproducir este episodio en el móvil, sin pasar por el botón de arriba.
            onReproducir?.let {
                FilledTonalIconButton(onClick = it, modifier = Modifier.size(40.dp)) {
                    Icono(Iconos.Reproducir, Frases.ficha.reproducirEste(episodio.etiqueta), color = LocalContentColor.current, tamano = 22.dp)
                }
            }
            onMenu?.let {
                FilledTonalIconButton(onClick = it, modifier = Modifier.size(40.dp)) {
                    Icono(Iconos.Mas, Frases.acciones.opcionesDeEpisodio(episodio.etiqueta), color = LocalContentColor.current, tamano = 22.dp)
                }
            }
        }
    }
}

/**
 * «21 ene 2008 · 59 min» en un renglón si cabe; si no (la fila con imagen en un móvil), cada dato en su renglón y sin el
 * punto, que se quedaba colgado al final del primero. [cola] (el ✓ de visto) va detrás del último renglón, sin quitarle
 * ancho a los de arriba; si es él quien lo parte, un renglón con la fecha en cifras ([pieEnCifras]). Una fecha que ni así cabe (en inglés con el texto en Muy grande) va en cifras, «1/18/26», y no cortada;
 * TalkBack la lee con letras.
 */
@Composable
private fun PieEnTrozos(pie: PieEpisodio, modifier: Modifier = Modifier, cola: (@Composable () -> Unit)? = null) {
    val trozos = pie.texto.split(" · ")
    val breves = pie.breve.split(" · ")
    val estilo = MaterialTheme.typography.bodyMedium
    Layout(
        content = {
            Texto(sinPartirTrozos(pie.texto), color = Colores.Texto2, estilo = estilo, maxLines = 1)
            trozos.forEach { Texto(it.replace(' ', '\u00A0'), color = Colores.Texto2, estilo = estilo, maxLines = 1) }
            breves.forEachIndexed { i, breve ->
                Texto(
                    breve.replace(' ', '\u00A0'), color = Colores.Texto2, estilo = estilo, maxLines = 1,
                    modifier = Modifier.semantics { contentDescription = trozos[i] },
                )
            }
            Texto(
                sinPartirTrozos(pie.breve), color = Colores.Texto2, estilo = estilo, maxLines = 1,
                modifier = Modifier.semantics { contentDescription = pie.texto },
            )
            if (cola != null) Box { cola() }
        },
        modifier = modifier,
    ) { medibles, limites ->
        val sueltos = limites.copy(minWidth = 0, minHeight = 0)
        val marca = if (cola != null) medibles.last().measure(sueltos) else null
        val hueco = if (marca != null) HUECO_COLA.roundToPx() + marca.width else 0
        val entero = medibles.first()
        val largos = medibles.subList(1, 1 + trozos.size)
        val cortos = medibles.subList(1 + trozos.size, 1 + trozos.size + breves.size)
        val enteroEnCifras = medibles[1 + trozos.size + breves.size]
        val mide = entero.maxIntrinsicWidth(limites.maxHeight)
        val enCifras = pieEnCifras(mide, enteroEnCifras.maxIntrinsicWidth(limites.maxHeight), limites.maxWidth, hueco)
        val renglones = if (enCifras) null
        else renglonesDelPie(mide, largos.map { it.maxIntrinsicWidth(limites.maxHeight) }, limites.maxWidth, hueco)
        // El último renglón comparte el ancho con la marca; los de arriba lo tienen entero.
        val conMarca = sueltos.copy(maxWidth = (limites.maxWidth - hueco).coerceAtLeast(0))
        val piezas = renglones?.mapIndexed { i, enBreve ->
            (if (enBreve) cortos[i] else largos[i]).measure(if (i == renglones.lastIndex) conMarca else sueltos)
        } ?: listOf((if (enCifras) enteroEnCifras else entero).measure(conMarca))
        val ultima = piezas.last()
        layout(maxOf(piezas.maxOf { it.width }, ultima.width + hueco), piezas.sumOf { it.height }) {
            var y = 0
            piezas.forEach { it.place(0, y); y += it.height }
            marca?.place(ultima.width + hueco - marca.width, y - ultima.height + (ultima.height - marca.height) / 2)
        }
    }
}

private val HUECO_COLA = 4.dp

/** Desde aquí caben los tres botones de la fila en un renglón sin quitarle sitio al nombre. */
private const val ANCHO_TRES_BOTONES = 600
private val ALTO_FILA = 60.dp
private val ANCHO_ESCENA = 80.dp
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
