package app.balootv.movil.ui.componentes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.carteles.ContenidoCartel
import app.balootv.cerebro.carteles.EjemploCartel
import app.balootv.cerebro.carteles.EstiloCartel
import app.balootv.cerebro.carteles.EtiquetaCartel
import app.balootv.cerebro.carteles.OpcionesCarteles
import app.balootv.cerebro.carteles.TituloDeEjemplo
import app.balootv.cerebro.carteles.VistoEnCartel
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.carteles.CartelAPintar
import app.balootv.movil.carteles.LocalCarteles
import app.balootv.movil.ui.tema.LocalCatalogo
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.Movimiento
import coil3.compose.AsyncImage
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.crossfade

/**
 * Un cartel de la vista previa de Ajustes › Catálogo › «Carteles»: el título real [titulo] pintado como dice [o], en el
 * estado de [caso] (a medias, visto, en Mi lista, novedad…). Lo que lleva escrito ya se sabe, así que sale de una vez
 * y, al cambiar una opción, pasa de una imagen a otra sin volver al hueco. Sin [titulo] (aún no ha llegado, o no hay
 * conexión ni nada guardado) queda su hueco. [grande]: el de arriba de la pantalla, con la imagen a más resolución.
 * No se toca: no abre nada.
 */
@Composable
fun CartelDeEjemplo(
    titulo: TituloDeEjemplo?, caso: EjemploCartel, o: OpcionesCarteles, ancho: Dp, modifier: Modifier = Modifier, grande: Boolean = false,
) {
    val forma = RoundedCornerShape(if (grande) Formas.Medio else Formas.Pequeno)
    var entrada by remember { mutableStateOf(false) }
    Box(
        modifier.width(ancho).aspectRatio(2f / 3f).clip(forma)
            // La Entrada tiene dos muescas por las que se ve lo de detrás.
            .background(if (entrada) Color.Transparent else Colores.Superficie)
            .then(if (titulo != null) Modifier.semantics { contentDescription = Frases.carteles.deEjemplo(titulo.nombre) } else Modifier),
    ) {
        if (titulo == null) return@Box
        val conClave = LocalCarteles.current.conClave
        val visto = caso == EjemploCartel.VISTO
        val avance = remember(titulo, caso) { titulo.avance(caso) }
        val tamano = if (grande) IMAGEN_GRANDE else IMAGEN_NORMAL
        val base = remember(titulo.cartel, tamano) { titulo.cartel?.replace("/$IMAGEN_NORMAL/", "/$tamano/") }
        val compuesto = remember(titulo, caso, o, conClave, tamano, LocalCatalogo.current) {
            if (o.talCual) null
            else ContenidoCartel.de(
                titulo.nombre, titulo.serie, base, titulo.fichaDe(caso), titulo.nota, avance, visto, o, titulo.webs, conClave,
                premio = titulo.premioDe(caso), tamanoImagen = tamano,
            )
        }
        // Sin su imagen (sin red y sin haberla bajado nunca), el cartel de siempre y no un hueco.
        var fallido by remember(compuesto) { mutableStateOf(false) }
        val contenido = compuesto.takeUnless { fallido }
        var pintado by remember { mutableStateOf(false) }
        entrada = contenido?.estilo == EstiloCartel.ENTRADA && pintado
        val anchoPx = with(LocalDensity.current) { ancho.roundToPx() }
        val anterior = remember { arrayOfNulls<MemoryCache.Key>(1) }
        if (contenido != null) {
            val contexto = LocalContext.current
            val peticion = remember(contenido, anchoPx) {
                ImageRequest.Builder(contexto).data(CartelAPintar(contenido, anchoPx)).crossfade(Movimiento.CORTO)
                    .placeholderMemoryCacheKey(anterior[0]).build()
            }
            AsyncImage(
                model = peticion, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                onSuccess = { anterior[0] = it.result.memoryCacheKey; pintado = true },
                onError = { fallido = true },
            )
        } else if (base != null) {
            Imagen(base, null, Modifier.fillMaxSize(), conFondo = false, gris = visto && o.visto == VistoEnCartel.GRIS)
        }
        if (contenido == null || pintado) {
            MarcasDelCartel(
                o = o, e = ancho / ANCHO_DE_LAS_MARCAS,
                logo = titulo.plataforma.takeIf { o.plataforma },
                vista = visto && o.visto == VistoEnCartel.MARCA,
                enLista = caso == EjemploCartel.EN_MI_LISTA && o.enMiLista,
                sinSubir = false,
                avance = avance.takeIf { o.porDondeVas },
                porSalir = contenido?.etiqueta == EtiquetaCartel.PROXIMAMENTE, bajan = contenido?.bajan == true,
                aLaIzquierda = contenido != null && o.marcasALaIzquierda,
            )
        }
    }
}

/** El ancho del cartel para el que están hechas las marcas: en uno mayor crecen en proporción. */
private val ANCHO_DE_LAS_MARCAS = 112.dp
private const val IMAGEN_NORMAL = "w342"
private const val IMAGEN_GRANDE = "w780"
