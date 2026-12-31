package app.balootv.movil.reproductor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.fuentes.Puntuado
import app.balootv.cerebro.reproduccion.AjusteImagen
import app.balootv.cerebro.reproduccion.DesfaseSubtitulos
import app.balootv.cerebro.reproduccion.FrasesPistas
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.ui.componentes.BotonSecundario
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.balootv.movil.ui.componentes.Hoja
import app.balootv.movil.ui.componentes.Icono
import app.balootv.movil.ui.componentes.Iconos
import app.balootv.movil.ui.tema.LocalCatalogo
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.Texto
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import app.balootv.cerebro.fuentes.ListasFuentes
import app.balootv.cerebro.fuentes.MotivoDescarte
import app.balootv.movil.ui.componentes.FilaPlegada
import app.balootv.movil.ui.componentes.ListaDeFuentes
import app.balootv.movil.ui.ficha.ElegirFuente

enum class HojaReproductor { AUDIO, SUBTITULOS, IMAGEN, FUENTES }

/** Las hojas del reproductor: audio, subtítulos (los del idioma en que se ve y, plegados, los de otro), imagen (`AjusteImagen`) y «Cambiar enlace». */
@Composable
fun HojasReproductor(
    hoja: HojaReproductor?,
    e: EstadoReproductor,
    onCerrar: () -> Unit,
    onAudio: (String) -> Unit,
    onSubtitulos: (String) -> Unit,
    onFuente: (Puntuado) -> Unit,
    onAdelantar: () -> Unit = {},
    onRetrasar: () -> Unit = {},
    onRestablecer: () -> Unit = {},
    onImagen: (AjusteImagen) -> Unit = {},
    onReintentarLista: () -> Unit = {},
    onDescartar: (MotivoDescarte) -> Unit = {},
    onSiguiente: (PeticionReproduccion) -> Unit = {},
    onDejarSiguiente: () -> Unit = {},
) {
    // Con «Preguntar siempre», los enlaces del siguiente episodio sobre el que se ve.
    Hoja(visible = e.eligiendo != null, onCerrar = onDejarSiguiente) {
        e.eligiendo?.let { s -> ElegirFuente(s.lista, s.titulo, e.servicio, e.variosServicios, ayuda = null, onSiguiente) }
    }
    Hoja(visible = hoja == HojaReproductor.AUDIO, onCerrar = onCerrar) {
        Titulo(Frases.reproductor.audio)
        e.audios.forEach { o -> FilaHoja(o.texto, null, o.elegida) { onAudio(o.clave) } }
    }
    Hoja(visible = hoja == HojaReproductor.SUBTITULOS, onCerrar = onCerrar) {
        Titulo(Frases.ajustes.subtitulos)
        // Lo latino y lo hecho con traductor no salen.
        e.subtitulos.forEach { o -> FilaHoja(o.texto, null, o.elegida, origen = o.origen) { onSubtitulos(o.clave) } }
        // Solo informa: por qué no hay ninguno completo, o que aún se buscan.
        e.sinSubtitulos?.let { s ->
            Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (e.buscandoSubtitulos) {
                    Texto(Frases.reproductor.buscandoSubtitulos, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
                } else {
                    Texto(s.titulo, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
                    s.porque?.let { Texto(it, color = Colores.Texto2, estilo = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        OtrosIdiomas(e.otrosSubtitulos, onSubtitulos)
        if (e.subtitulos.size > 1 || e.otrosSubtitulos.isNotEmpty()) Sincronizar(e.desfaseSubtitulosMs, onAdelantar, onRetrasar, onRestablecer)
    }
    Hoja(visible = hoja == HojaReproductor.IMAGEN, onCerrar = onCerrar) {
        Titulo(AjusteImagen.TITULO)
        AjusteImagen.entries.forEach { a -> FilaHoja(a.nombre, a.explicacion, a == e.ajusteImagen) { onImagen(a) } }
        Texto(
            Frases.reproductor.pellizca,
            color = Colores.Texto2,
            estilo = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(vertical = 8.dp),
        )
    }
    Hoja(visible = hoja == HojaReproductor.FUENTES, onCerrar = onCerrar) {
        Titulo(Frases.ficha.cambiarEnlace)
        // Lo que suena no es lo que se pidió: se aparta y se pasa al siguiente. Arriba, para no tener que buscarlo.
        if (e.descartable && e.fase is Fase.Reproduciendo) {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MotivoDescarte.entries.forEach { m -> BotonSecundario(m.boton(e.idiomas.contenido, e.rodadaEnEspanol), { onDescartar(m) }, Modifier.weight(1f)) }
            }
            e.aviso?.let {
                Texto(
                    it, estilo = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        // Con el enlace elegido en la ficha, la lista llega un poco después.
        if (e.fuentes.isEmpty() && e.listaFallida) {
            // Sin red o con las fuentes caídas: se dice y se deja volver a buscar.
            Texto(
                Frases.reproductor.sinListaDeFuentes,
                color = Colores.Texto2,
                estilo = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            BotonSecundario(Frases.cuentas.reintentar, onReintentarLista, Modifier.fillMaxWidth())
        } else if (e.fuentes.isEmpty()) {
            Texto(
                // Vacía sin buscar: la única que había se quitó por no traer castellano (aviso de idioma).
                if (e.buscandoFuentes) Frases.reproductor.buscandoFuentes else Frases.reproductor.sinOtrasFuentes,
                color = Colores.Texto2,
                estilo = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        // La que suena, con el audio de verdad (el nombre de la publicación a veces lo dice mal).
        val lista = remember(e.fuentes, e.recomendada, e.sonando, e.variosServicios, e.servicio, e.anime, e.audioFuente, e.grupoAnterior, e.rodadaEnEspanol, app.balootv.cerebro.fuentes.VistaEnlacesAparato.actual, LocalCatalogo.current) {
            ListasFuentes.de(e.fuentes, e.recomendada, e.sonando, e.variosServicios, e.servicio, e.anime, e.audioFuente, e.grupoAnterior, rodadaEnEspanol = e.rodadaEnEspanol)
        }
        ListaDeFuentes(lista, onElegir = { onFuente(it.fuente) })
    }
}

/**
 * Los subtítulos de otro idioma, plegados tras «Ver otros idiomas». Cada vez que se abre la hoja vuelven plegados, salvo que se esté
 * viendo uno de ellos.
 */
@Composable
private fun OtrosIdiomas(otros: List<Opcion>, onSubtitulos: (String) -> Unit) {
    if (otros.isEmpty()) return
    var desplegado by remember { mutableStateOf(otros.any { it.elegida }) }
    FilaPlegada(if (desplegado) FrasesPistas.OCULTAR_OTROS else FrasesPistas.VER_OTROS, desplegado) { desplegado = !desplegado }
    if (desplegado) otros.forEach { o -> FilaHoja(o.texto, null, o.elegida, origen = o.origen) { onSubtitulos(o.clave) } }
}

/**
 * Los subtítulos a mano: adelantar o retrasar en pasos de 0,25 s, con el valor a la vista. La hoja no se cierra al
 * tocar, para ir probando mientras se oye el vídeo.
 */
@Composable
private fun Sincronizar(desfaseMs: Long, onAdelantar: () -> Unit, onRetrasar: () -> Unit, onRestablecer: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Texto(DesfaseSubtitulos.TITULO, estilo = MaterialTheme.typography.titleMedium)
        Texto(DesfaseSubtitulos.AYUDA, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
        Texto(
            DesfaseSubtitulos.texto(desfaseMs), estilo = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BotonSecundario(DesfaseSubtitulos.ADELANTAR, onAdelantar, Modifier.weight(1f), pie = Frases.reproductor.antes(Frases.formatos.segundos(0.25)))
            BotonSecundario(DesfaseSubtitulos.RETRASAR, onRetrasar, Modifier.weight(1f), pie = Frases.reproductor.despues(Frases.formatos.segundos(0.25)))
        }
        BotonSecundario(DesfaseSubtitulos.RESTABLECER, onRestablecer, Modifier.fillMaxWidth(), habilitado = desfaseMs != 0L)
    }
}

@Composable
private fun Titulo(texto: String) {
    Texto(texto, estilo = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
}

/** Una fila de las hojas del reproductor: texto, pie y la marca si es la elegida. */
@Composable
internal fun FilaHoja(texto: String, pie: String?, elegida: Boolean, origen: String? = null, onClick: () -> Unit) {
    // Con muchas pistas, la elegida puede quedar abajo: al abrir la hoja, la lista se desplaza hasta ella.
    val traer = remember { BringIntoViewRequester() }
    if (elegida) LaunchedEffect(Unit) {
        withFrameNanos { }
        traer.bringIntoView()
    }
    Row(
        Modifier
            .bringIntoViewRequester(traer)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Formas.Pequeno))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Texto(texto, estilo = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            pie?.let { Texto(it, color = Colores.Texto2, estilo = MaterialTheme.typography.bodySmall, maxLines = 1) }
        }
        // De dónde sale un subtítulo, en una palabra y apagada: se sabe sin quitarle sitio al nombre.
        origen?.let { Texto(it, color = Colores.Texto3, estilo = MaterialTheme.typography.bodySmall, maxLines = 1, modifier = Modifier.padding(start = 12.dp)) }
        Spacer(Modifier.width(12.dp))
        if (elegida) Icono(Iconos.Hecho, Frases.ajustes.elegida, tamano = 20.dp) else Spacer(Modifier.size(20.dp))
    }
}
