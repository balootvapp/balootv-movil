package app.balootv.movil.ui.componentes

import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import app.balootv.cerebro.carteles.Avance
import app.balootv.cerebro.carteles.ContenidoCartel
import app.balootv.cerebro.carteles.DatosCarteles
import app.balootv.cerebro.carteles.EsperaDeEstilo
import app.balootv.cerebro.carteles.EstiloCartel
import app.balootv.cerebro.carteles.EtiquetaCartel
import app.balootv.cerebro.carteles.FormaCartel
import app.balootv.cerebro.carteles.FormaNotas
import app.balootv.cerebro.carteles.LoSabido
import app.balootv.cerebro.carteles.OpcionesCarteles
import app.balootv.cerebro.carteles.ProgresoEnCarteles
import app.balootv.cerebro.carteles.SitioNota
import app.balootv.cerebro.carteles.TituloCartel
import app.balootv.cerebro.carteles.VistoEnCartel
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.carteles.CartelAPintar
import app.balootv.movil.carteles.LocalCarteles
import coil3.memory.MemoryCache
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import app.balootv.movil.ui.tema.LocalCatalogo
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.Movimiento
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Tipografia
import app.balootv.movil.ui.tema.Texto
import app.balootv.movil.ui.tema.TextoSinPartir

/**
 * Cartel 2:3 de TMDB. Con un estilo de Ajustes › Catálogo › «Carteles» que escribe algo y un título al que preguntar
 * ([para]), sale compuesto en una sola imagen (`CartelCompuesto`); si no, el de siempre: la imagen tal cual y, sin
 * ella, el título sobre la superficie. El [pie] va debajo en gris.
 *
 * Las marcas van encima y son las mismas en todos los estilos: el logo de la plataforma arriba a la izquierda, y a la
 * derecha el círculo blanco con ✓ de lo ya visto ([vista], `LocalVistos`) o la marca de Mi lista ([enLista],
 * `LocalEnTuLista`); si las dos, gana vista. [sinSubir] pone un punto discreto arriba a la derecha: aún espera en la
 * cola de Trakt. Cada marca se puede quitar en «Carteles». Sin [onClick] no reacciona a nada.
 *
 * Por debajo de 64 dp de ancho (resultados de Buscar, candidatos, las hojas) no se compone nunca.
 *
 * Sin cambio a la vista: mientras no se sabe lo que va escrito, el cartel no pinta el de siempre para cambiarlo
 * enseguida; deja su hueco ([EsperaDeEstilo]) y sale ya compuesto. Si tarda más del tope o falla, el de siempre.
 *
 * TalkBack lee el cartel entero como [descripcion] («Pensión Albatros, 2025»), con [accion] («Abrir la ficha»)
 * y, si hay [onLongClick], «Más acciones»; con [descripcion] null es decorativo (va dentro de una fila que ya dice el título).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Cartel(
    url: String?,
    titulo: String,
    logoPlataforma: String?,
    pie: String?,
    ancho: Dp = 78.dp,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    descripcion: String? = titulo,
    sinSubir: Boolean = false,
    accion: String = Frases.navegacion.abrirLaFicha,
    vista: Boolean = false,
    enLista: Boolean = false,
    para: TituloCartel? = null,
) {
    val forma = RoundedCornerShape(Formas.Pequeno)
    val enUso = LocalCarteles.current
    val o = enUso.opciones
    // En los carteles pequeños (resultados de Buscar) el logo y la marca encogen para no tapar media imagen.
    val pequeno = ancho != Dp.Unspecified && ancho < ANCHO_MINIMO_COMPUESTO
    val avance = if (para != null && !pequeno && !vista && (o.porDondeVas || o.aspecto.ano)) ProgresoEnCarteles.de(enUso.avances, para) else null
    val compuesto = if (para != null && !pequeno && !o.talCual) contenidoDe(para, url, titulo, o, enUso.datos, avance, vista) else null
    // Si su imagen no llega, el cartel de siempre (hasta que vuelva a salir en pantalla) y no un hueco.
    var fallido by remember(compuesto?.contenido) { mutableStateOf(false) }
    val contenido = compuesto?.contenido.takeUnless { fallido }
    var medido by remember { mutableIntStateOf(0) }
    val anchoPx = if (ancho != Dp.Unspecified) with(LocalDensity.current) { ancho.roundToPx() } else medido
    // Lo último pintado: al llegar un dato más (la nota), se pasa de una imagen a otra sin volver al hueco.
    val pintada = remember(para) { arrayOfNulls<MemoryCache.Key>(1) }
    var pintado by remember(para) { mutableStateOf(false) }
    // Si el de siempre ya salió (lo escrito tardó más del tope), no se vuelve al hueco: se queda debajo hasta que el
    // compuesto ha terminado de entrar encima.
    var salioBasico by remember(para) { mutableStateOf(false) }
    var tapado by remember(para) { mutableStateOf(false) }
    val hueco = compuesto != null && !fallido && (compuesto.hueco || contenido != null && !salioBasico && (anchoPx == 0 || !pintado))
    val basico = contenido == null && !hueco
    SideEffect { if (basico && compuesto != null && !salioBasico) salioBasico = true }
    LaunchedEffect(pintado) {
        if (pintado) {
            delay(Movimiento.CORTO * 2L)
            tapado = true
        }
    }
    val basicoDebajo = contenido != null && salioBasico && !tapado
    val marcaVista = vista && o.visto == VistoEnCartel.MARCA
    val marcaLista = enLista && !vista && o.enMiLista
    val dicho = descripcion?.let { d ->
        listOfNotNull(d, if (vista) Frases.miLista.vistaCorto else Frases.miLista.enTuListaCorto.takeIf { enLista }, contenido?.nota?.let { Frases.carteles.nota(it) }).joinToString(", ")
    }
    Column(modifier.width(ancho), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(forma)
                // La Entrada tiene dos muescas por las que se ve lo de detrás.
                .background(if (contenido?.estilo == EstiloCartel.ENTRADA && pintado && !basicoDebajo) Color.Transparent else Colores.Superficie)
                .then(if (ancho == Dp.Unspecified) Modifier.onSizeChanged { medido = it.width } else Modifier)
                .then(if (dicho != null) Modifier.semantics(mergeDescendants = true) { contentDescription = dicho } else Modifier)
                .then(
                    if (onClick != null) {
                        Modifier.combinedClickable(
                            onClickLabel = accion,
                            onLongClickLabel = if (onLongClick != null) Frases.navegacion.masAcciones else null,
                            role = Role.Button,
                            onClick = onClick,
                            onLongClick = onLongClick,
                        )
                    } else {
                        Modifier
                    },
                ),
        ) {
            if (basico || basicoDebajo) {
                // El título debajo de la imagen: se ve mientras llega y si no llega (sin red y sin caché). Lo de dentro no se
                // lee suelto: lo dice [descripcion].
                // Nunca partido por dentro de una palabra («Gladiat-or» en un cartel estrecho).
                TextoSinPartir(
                    titulo, estilo = Tipografia.escala.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 3,
                    modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(8.dp).clearAndSetSemantics {},
                )
                if (url != null) {
                    Imagen(url, null, Modifier.fillMaxWidth().aspectRatio(2f / 3f), conFondo = false, gris = vista && o.visto == VistoEnCartel.GRIS)
                }
            }
            if (contenido != null && anchoPx > 0) {
                val contexto = LocalContext.current
                val peticion = remember(contenido, anchoPx) {
                    ImageRequest.Builder(contexto).data(CartelAPintar(contenido, anchoPx)).crossfade(Movimiento.CORTO)
                        .placeholderMemoryCacheKey(pintada[0]).build()
                }
                AsyncImage(
                    model = peticion, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f),
                    onSuccess = { pintada[0] = it.result.memoryCacheKey; pintado = true },
                    onError = { fallido = true },
                )
            }
            // Con el hueco no hay imagen, ni nombre, ni marcas: todo sale a la vez.
            if (!hueco) {
                MarcasDelCartel(
                    o = o, e = if (pequeno) ESCALA_PEQUENO else o.tamano.factor,
                    logo = logoPlataforma.takeIf { o.plataforma }, vista = marcaVista, enLista = marcaLista, sinSubir = sinSubir,
                    avance = avance.takeIf { o.porDondeVas },
                    porSalir = contenido?.etiqueta == EtiquetaCartel.PROXIMAMENTE, bajan = contenido?.bajan == true,
                    aLaIzquierda = contenido != null && o.marcasALaIzquierda,
                )
            }
        }
        if (pie != null) {
            Texto(pie, color = Colores.Texto2, estilo = Tipografia.escala.bodySmall, maxLines = 2, modifier = Modifier.clearAndSetSemantics {})
        }
    }
}

/** Por debajo de este ancho el cartel no se compone: las letras no se leerían. */
private val ANCHO_MINIMO_COMPUESTO = 64.dp

/** Lo que encogen las marcas en un cartel pequeño. */
private const val ESCALA_PEQUENO = 0.8f

/** Lo que se sabe del cartel con estilo de un título: qué pintar (null: aún nada, o el de siempre) y si deja su hueco. */
private class Compuesto(val contenido: ContenidoCartel?, val hueco: Boolean)

/**
 * Lo que va en el cartel de [para] con el estilo de [o]: lo que ya está en memoria sale al momento y lo que falta se
 * pide una vez (la petición se corta si el cartel sale de la pantalla). Misma regla que la tele.
 */
@Composable
private fun contenidoDe(
    para: TituloCartel, cartel: String?, nombre: String, o: OpcionesCarteles, datos: DatosCarteles, avance: Avance?, visto: Boolean,
): Compuesto {
    val conClave = datos.conClave()
    // Lo que se pide depende de estas opciones; con otra letra o en otra escala vale lo mismo.
    val pide = listOf(LocalRegion.current, o.arte, o.aspecto.genero, o.aspecto.ano, o.aspecto.nota, o.websEnUso(conClave).takeIf { o.aspecto.nota.conWebs }, o.conFechas, o.premios)
    var sabido by remember(para, pide, datos) { mutableStateOf(LoSabido.ahora(para, o, datos)) }
    if (sabido.falta || sabido.faltaPremio) {
        LaunchedEffect(para, pide, datos) { sabido = LoSabido.pedir(para, o, datos) }
    }
    val s = sabido
    // Si lo que falta tarda, el cartel de siempre.
    val pasado = if (s.falta) produceState(false, para, pide) { delay(EsperaDeEstilo.TOPE_MS); value = true }.value else false
    val hueco = !EsperaDeEstilo.pinta(esperaEstilo = true, talCual = false, falta = s.falta, fallo = s.fallo, pasado = pasado)
    val contenido = remember(s, cartel, nombre, o, avance, visto, conClave, LocalCatalogo.current) {
        if (s.falta || s.fallo) null
        else ContenidoCartel.de(nombre, para.serie, cartel, s.ficha, s.nota, avance, visto, o, s.webs, conClave, premio = s.premio)
            .takeIf { it.escrito || it.conTitulo || it.etiqueta != null }
    }
    return Compuesto(contenido, hueco)
}

/**
 * Las marcas de un cartel, iguales en todos los estilos; crecen con el cartel ([e]: lo que mide respecto al Normal).
 * [porSalir]: con la etiqueta de lo que aún no se puede ver, sin plataforma. [bajan]: dejan sitio a la etiqueta de
 * arriba. [aLaIzquierda]: con las notas en columna a la derecha, visto y Mi lista van bajo la plataforma.
 */
@Composable
internal fun BoxScope.MarcasDelCartel(
    o: OpcionesCarteles, e: Float, logo: String?, vista: Boolean, enLista: Boolean, sinSubir: Boolean, avance: Avance?,
    porSalir: Boolean, bajan: Boolean, aLaIzquierda: Boolean,
) {
    val margen = 6.dp * e
    val lado = 20.dp * e
    val arriba = if (bajan || porSalir) 17.dp * e else margen
    val conLogo = logo != null && !porSalir
    if (logo != null && conLogo) {
        Imagen(logo, null, Modifier.align(Alignment.TopStart).padding(start = margen, top = arriba).size(lado).clip(RoundedCornerShape(Formas.Marca)))
    }
    val sitio = if (!aLaIzquierda || porSalir) Modifier.align(Alignment.TopEnd).padding(end = margen, top = arriba)
    else Modifier.align(Alignment.TopStart).padding(start = margen, top = if (conLogo) arriba + lado + 4.dp * e else arriba)
    when {
        // Vista: del mismo tamaño que la de Mi lista, en círculo con ✓; si el título está visto y en Mi lista, gana esta.
        vista -> Box(sitio.size(lado).background(Colores.Elegido, Formas.Pildora), contentAlignment = Alignment.Center) {
            Icono(Iconos.Hecho, null, color = Colores.SobreElegido, tamano = 15.dp * e)
        }
        // Ya en Mi lista: discreta, con el icono de «ya en Mi lista», distinta del círculo con ✓ de vista. Sobre el velo
        // de las imágenes y no en cristal, que en un cartel claro no se veía.
        enLista -> Box(sitio.size(lado).background(Colores.VeloImagen, RoundedCornerShape(Formas.Marca)), contentAlignment = Alignment.Center) {
            Icono(Iconos.Apuntada, null, color = Colores.SobreImagen, tamano = 14.dp * e)
        }
        sinSubir -> Box(sitio.size(18.dp).clip(Formas.Pildora).background(Colores.SuperficieAlta), contentAlignment = Alignment.Center) {
            Box(Modifier.size(6.dp).background(Colores.Texto2, Formas.Pildora))
        }
    }
    // Por dónde vas; en la Entrada lo dicen los puntos.
    if (avance != null && o.estilo != EstiloCartel.ENTRADA) {
        // Sobre una pestaña o una barra clara, lo que falta va en oscuro: en blanco no se vería dónde acaba.
        val pegada = o.look.forma.let { it == FormaCartel.PESTANA || it == FormaCartel.BARRA } && o.conLinea ||
            o.sitioNota == SitioNota.ABAJO && o.formaNotas.let { it == FormaNotas.PESTANA || it == FormaNotas.BARRA }
        Box(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp * e)
                .background(if (pegada) Colores.VeloImagen else Colores.SobreImagen.copy(alpha = 0.28f)),
        ) {
            Box(Modifier.fillMaxWidth(avance.fraccion.coerceIn(0f, 1f)).height(3.dp * e).background(Colores.SobreImagen))
        }
    }
}

/**
 * Imagen de red con el fundido de 200 ms y, con [conFondo], la superficie mientras llega o si no llega. [gris]: sin
 * color (lo ya visto, con «En gris»).
 */
@Composable
internal fun Imagen(url: String, descripcion: String?, modifier: Modifier = Modifier, conFondo: Boolean = true, gris: Boolean = false) {
    val contexto = LocalContext.current
    val peticion = remember(url) { ImageRequest.Builder(contexto).data(url).crossfade(Movimiento.CORTO).build() }
    AsyncImage(
        model = peticion,
        contentDescription = descripcion,
        placeholder = if (conFondo) ColorPainter(Colores.Superficie) else null,
        error = if (conFondo) ColorPainter(Colores.Superficie) else null,
        contentScale = ContentScale.Crop,
        colorFilter = if (gris) FiltroGris else null,
        modifier = modifier,
    )
}

/** Lo ya visto con «En gris», en el cartel de siempre: sin color y algo más oscuro, como lo pinta el compuesto. */
private val FiltroGris = ColorFilter.colorMatrix(
    ColorMatrix().apply { setToSaturation(0f) }.also { m -> listOf(0, 1, 2, 5, 6, 7, 10, 11, 12).forEach { m.values[it] *= 0.8f } },
)

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10)
@Composable
private fun VistaCartel() = TemaBalooTV {
    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Cartel(null, "Faro de invierno", null, null, onClick = {})
        Cartel(null, "Pensión Albatros", null, "2025", sinSubir = true)
        Cartel(null, "El cartógrafo", null, "2023", vista = true)
        Cartel(null, "Ciudad de sal", null, "2024", enLista = true)
    }
}
