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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import app.balootv.movil.ui.componentes.BotonSecundario
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.balootv.movil.ui.componentes.Hoja
import app.balootv.movil.ui.componentes.Icono
import app.balootv.movil.ui.componentes.Iconos
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.Texto
import app.balootv.cerebro.servicio.siglas
import java.util.Locale

enum class HojaReproductor { AUDIO, SUBTITULOS, IMAGEN, FUENTES }

/** Las hojas del reproductor: audio, subtítulos (solo castellano), imagen (`AjusteImagen`) y «Cambiar fuente». */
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
) {
    Hoja(visible = hoja == HojaReproductor.AUDIO, onCerrar = onCerrar) {
        Titulo("Audio")
        e.audios.forEach { o -> Fila(o.texto, null, o.elegida) { onAudio(o.clave) } }
    }
    Hoja(visible = hoja == HojaReproductor.SUBTITULOS, onCerrar = onCerrar) {
        Titulo("Subtítulos")
        e.subtitulos.forEach { o -> Fila(o.texto, null, o.elegida) { onSubtitulos(o.clave) } }
        if (e.subtitulos.size <= 1) {
            Texto(
                "Esta fuente no trae subtítulos en castellano y OpenSubtitles no tiene.",
                color = Colores.Texto2,
                estilo = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        } else {
            Sincronizar(e.desfaseSubtitulosMs, onAdelantar, onRetrasar, onRestablecer)
        }
    }
    Hoja(visible = hoja == HojaReproductor.IMAGEN, onCerrar = onCerrar) {
        Titulo(AjusteImagen.TITULO)
        AjusteImagen.entries.forEach { a -> Fila(a.nombre, a.explicacion, a == e.ajusteImagen) { onImagen(a) } }
        Texto(
            "También puedes pellizcar la imagen: abre los dedos para rellenar y ciérralos para ajustar.",
            color = Colores.Texto2,
            estilo = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(vertical = 8.dp),
        )
    }
    Hoja(visible = hoja == HojaReproductor.FUENTES, onCerrar = onCerrar) {
        Titulo("Cambiar fuente")
        LazyColumn(Modifier.heightIn(max = 420.dp)) {
            items(e.fuentes, key = { it.candidato.enlace?.url ?: it.candidato.texto }) { f ->
                // Con varios servicios, de cuál viene (TB, RD, PM, AD). Sin `addon`: es el servidor de la fuente pegada
                // (`FuentesUsuario.nombre`), no un nombre que diga nada.
                val servicio = f.candidato.servicio?.nombre ?: e.servicio
                val pie = listOfNotNull(
                    f.candidato.servicio?.siglas,
                    f.candidato.bytes?.let { String.format(Locale.forLanguageTag("es-ES"), "%.1f GB", it / 1e9) },
                    if (f.candidato.enCache) "En $servicio" else "Aún no está en $servicio",
                ).joinToString(" · ")
                // La que suena, con el audio de verdad (el nombre de la publicación a veces lo dice mal).
                val suena = e.urlFuente != null && f.candidato.enlace?.url == e.urlFuente
                Fila(if (suena) e.fuente ?: f.linea else f.linea, pie, suena) { onFuente(f) }
            }
        }
    }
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
            BotonSecundario(DesfaseSubtitulos.ADELANTAR, onAdelantar, Modifier.weight(1f), pie = "0,25 s antes")
            BotonSecundario(DesfaseSubtitulos.RETRASAR, onRetrasar, Modifier.weight(1f), pie = "0,25 s después")
        }
        BotonSecundario(DesfaseSubtitulos.RESTABLECER, onRestablecer, Modifier.fillMaxWidth(), habilitado = desfaseMs != 0L)
    }
}

@Composable
private fun Titulo(texto: String) {
    Texto(texto, estilo = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
}

@Composable
private fun Fila(texto: String, pie: String?, elegida: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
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
        Spacer(Modifier.width(12.dp))
        if (elegida) Icono(Iconos.Hecho, "Elegida", tamano = 20.dp) else Spacer(Modifier.size(20.dp))
    }
}
