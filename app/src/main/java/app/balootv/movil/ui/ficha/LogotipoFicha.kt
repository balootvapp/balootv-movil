package app.balootv.movil.ui.ficha

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.cabecera.HuecoDeFicha
import app.balootv.cerebro.cabecera.HuecoTitulo
import app.balootv.cerebro.cabecera.ImagenesDeLogo
import app.balootv.cerebro.cabecera.LogoSabido
import app.balootv.cerebro.cabecera.TratoLogo
import app.balootv.cerebro.carteles.ContenidoCartel
import app.balootv.cerebro.carteles.DatosCarteles
import app.balootv.cerebro.carteles.FichaCartel
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Movimiento
import app.balootv.movil.ui.tema.Texto
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Lo que va en el sitio del título de la ficha. */
sealed interface LogoFicha {
    /** Nada todavía, con su sitio guardado: se está trayendo el logotipo. */
    data object Vacio : LogoFicha

    /** El nombre escrito: no tiene logotipo, no se leería o no ha llegado a tiempo. */
    data object Texto : LogoFicha

    /** Su logotipo, listo para pintar. [enBlanco]: es tan oscuro que se pinta su silueta en blanco. */
    class Imagen(val imagen: ImageBitmap, val enBlanco: Boolean) : LogoFicha
}

/**
 * Los logotipos de las fichas, ya mirados para el fondo oscuro: se bajan con el cargador de siempre (su caché de disco
 * incluida), se mira una muestra de sus píxeles ([TratoLogo]) y se guardan en memoria los últimos [TOPE] con su trato.
 * Los que no se leerían no se guardan: en su sitio sale el nombre.
 */
@Singleton
class ImagenesDeLogoAndroid @Inject constructor(@ApplicationContext private val contexto: Context) : ImagenesDeLogo {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val enCurso = ConcurrentHashMap<String, Deferred<Boolean>>()

    private val memoria = Collections.synchronizedMap(object : LinkedHashMap<String, LogoFicha.Imagen>(TOPE, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LogoFicha.Imagen>?) = size > TOPE
    })

    /** No va a disco: tras reiniciar se miran otra vez al traerlos. */
    private val ilegibles = Collections.synchronizedMap(object : LinkedHashMap<String, Unit>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Unit>?) = size > TOPE_ILEGIBLES
    })

    fun imagen(url: String): LogoFicha.Imagen? = memoria[url]

    override fun enMemoria(url: String): Boolean = memoria.containsKey(url)

    override fun ilegible(url: String): Boolean = ilegibles.containsKey(url)

    /** En su propio ámbito: sigue aunque la ficha que la pidió se cierre, y la próxima vez ya está. */
    override suspend fun cargar(url: String): Boolean = enCurso.computeIfAbsent(url) {
        ambito.async(start = CoroutineStart.LAZY) {
            try {
                // En memoria normal, no de la GPU: hay que leerle los píxeles.
                val peticion = ImageRequest.Builder(contexto).data(url).allowHardware(false).build()
                val r = SingletonImageLoader.get(contexto).execute(peticion) as? SuccessResult ?: return@async false
                val bits = r.image.toBitmap()
                when (TratoLogo.de(muestra(bits))) {
                    TratoLogo.NOMBRE -> ilegibles[url] = Unit
                    TratoLogo.EN_BLANCO -> memoria[url] = LogoFicha.Imagen(bits.asImageBitmap(), enBlanco = true)
                    TratoLogo.TAL_CUAL -> memoria[url] = LogoFicha.Imagen(bits.asImageBitmap(), enBlanco = false)
                }
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            } finally {
                enCurso.remove(url)
            }
        }
    }.await()

    private companion object {
        const val TOPE = 40
        const val TOPE_ILEGIBLES = 1_000

        /** Una muestra de [TratoLogo.ANCHO_MUESTRA] píxeles de ancho, en 0xAArrggbb. */
        fun muestra(b: Bitmap): IntArray {
            val w = TratoLogo.ANCHO_MUESTRA
            val h = (w * b.height / b.width.toFloat()).toInt().coerceIn(1, 2 * w)
            val chico = Bitmap.createScaledBitmap(b, w, h, true)
            val p = IntArray(w * h)
            chico.getPixels(p, 0, w, 0, 0, w, h)
            if (chico !== b) chico.recycle()
            return p
        }
    }
}

/**
 * El logotipo del título de una ficha, como en la app de Android TV: el de TMDB en castellano y, si no hay, en inglés o
 * el que no dice idioma (lo elige [app.balootv.cerebro.carteles.LectorFichaCartel]). Su dirección sale de la ficha de
 * su cartel, la misma que usan los carteles con estilo, pedida una vez y guardada días.
 */
class LogosDeFicha @Inject constructor(private val datos: DatosCarteles, private val imagenes: ImagenesDeLogoAndroid) {
    private fun sabido(f: FichaCartel?): LogoSabido = when {
        f?.logo != null -> LogoSabido.Con(ContenidoCartel.direccion(f.logo!!, TAMANO))
        f?.conImagenes == true -> LogoSabido.Sin
        else -> LogoSabido.NoSeSabe
    }

    private fun tipo(t: Tipo) = if (t == Tipo.SERIE) "series" else "movie"

    /** Lo que toca al momento con lo que ya hay en memoria. */
    fun inicial(tipo: Tipo, tmdbId: Int): LogoFicha {
        val fichas = datos.fichas ?: return LogoFicha.Texto
        return aFicha(HuecoDeFicha.inicial(sabido(fichas.sabida("tmdb:$tmdbId", null, tipo(tipo))), imagenes))
    }

    /** Lo que toca en el sitio del título, de principio a fin ([HuecoDeFicha.flujo]). [alVerse]: vuelve cuando la ficha se ve. */
    fun de(tipo: Tipo, tmdbId: Int, alVerse: suspend () -> Unit): Flow<LogoFicha> {
        val fichas = datos.fichas
        val id = "tmdb:$tmdbId"
        return HuecoDeFicha.flujo(
            sabido = fichas?.let { sabido(it.sabida(id, null, tipo(tipo))) } ?: LogoSabido.Sin,
            imagenes = imagenes,
            graciaMs = GRACIA_MS,
            graciaConLogoMs = GRACIA_CON_LOGO_MS,
            alVerse = alVerse,
            // Sin ficha es que no se ha podido pedir: no se sabe.
            pedir = { fichas?.ficha(id, null, tipo(tipo))?.let { sabido(it.copy(conImagenes = true)) } ?: LogoSabido.NoSeSabe },
        ).map(::aFicha)
    }

    private fun aFicha(h: HuecoTitulo): LogoFicha = when (h) {
        HuecoTitulo.Vacio -> LogoFicha.Vacio
        HuecoTitulo.Texto -> LogoFicha.Texto
        // Si la memoria la ha soltado entretanto, el nombre.
        is HuecoTitulo.Logotipo -> imagenes.imagen(h.url) ?: LogoFicha.Texto
    }

    private companion object {
        /** Sobra para la caja más grande ([MedidasLogo]) en una pantalla de mucha densidad. */
        const val TAMANO = "w500"

        /**
         * Lo que se espera al logotipo con el sitio vacío. Algo más que en la cabecera de la tele (700 ms): aquí no se pasa
         * de un título a otro, la ficha se queda abierta, y con datos móviles la primera vez tarda más. En el emulador, con
         * 700 ms, dos de doce fichas nuevas se quedaban con el nombre.
         */
        const val GRACIA_MS = 1_000L

        /**
         * Lo que se espera cuando ya se sabe que tiene logotipo y cuál es. Al abrir la app directa en una ficha, la
         * imagen sale de disco con el arranque cargado y a veces pasaba del segundo: salía el nombre de un título cuyo
         * logotipo se había visto minutos antes.
         */
        const val GRACIA_CON_LOGO_MS = 3_000L
    }
}

/**
 * El título de la ficha: su logotipo, y solo si no lo tiene o no llega a tiempo, su nombre escrito. Mientras se sabe, su
 * sitio vacío: nunca se ve el nombre y luego el logotipo. El logotipo crece hacia arriba, sobre la imagen, y por abajo
 * ocupa lo que un renglón del nombre, así que al entrar no mueve nada de lo de debajo. Lo que entra tras el sitio vacío
 * lo hace con un fundido; lo que ya estaba listo, directo.
 */
@Composable
internal fun TituloDeFicha(titulo: String, logo: LogoFicha, anchoColumna: Dp, altoLibre: Dp, tableta: Boolean) {
    val estilo = MaterialTheme.typography.headlineMedium
    val renglon = with(LocalDensity.current) { estilo.lineHeight.toDp() }
    val alfa = remember { Animatable(if (logo == LogoFicha.Vacio) 0f else 1f) }
    LaunchedEffect(logo == LogoFicha.Vacio) {
        if (logo != LogoFicha.Vacio) alfa.animateTo(1f, Movimiento.transicion(Movimiento.MEDIO))
    }
    val fundido = Modifier.graphicsLayer { alpha = alfa.value }
    when (logo) {
        LogoFicha.Vacio -> Spacer(Modifier.height(renglon))
        LogoFicha.Texto -> Texto(titulo, fundido, estilo = estilo)
        is LogoFicha.Imagen -> {
            val m = MedidasLogo.de(logo.imagen.width / logo.imagen.height.toFloat(), anchoColumna.value, altoLibre.value, tableta)
            Image(
                logo.imagen, contentDescription = titulo,
                modifier = Modifier
                    .layout { medible, limites ->
                        val p = medible.measure(limites.copy(minWidth = 0, minHeight = 0))
                        val alto = renglon.roundToPx()
                        // Un poco de aire con la fila de la nota: el nombre lo trae en su renglón y la imagen no.
                        layout(p.width, alto) { p.place(0, alto - p.height - AIRE_LOGO.roundToPx()) }
                    }
                    .size(m.ancho.dp, m.alto.dp)
                    .then(fundido),
                alignment = Alignment.BottomStart,
                contentScale = ContentScale.Fit,
                colorFilter = if (logo.enBlanco) ColorFilter.tint(Colores.Texto, BlendMode.SrcIn) else null,
            )
        }
    }
}

private val AIRE_LOGO = 4.dp
