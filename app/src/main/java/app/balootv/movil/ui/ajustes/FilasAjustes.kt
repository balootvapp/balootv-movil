package app.balootv.movil.ui.ajustes

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.Layout
import app.balootv.movil.ui.tema.TextoSinPartir
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.balootv.movil.ui.componentes.Icono
import app.balootv.movil.ui.componentes.Iconos
import app.balootv.movil.ui.componentes.translucido
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.LocalPaleta
import app.balootv.movil.ui.tema.Texto

/**
 * Un grupo de filas de Ajustes: un solo contenedor translúcido con las filas dentro, separadas por una línea de tono
 * (no una tarjeta por cosa). [titulo], encima y fuera del contenedor, si el grupo lo necesita.
 */
@Composable
fun GrupoAjustes(titulo: String? = null, modifier: Modifier = Modifier, filas: @Composable ColumnScope.() -> Unit) {
    Column(modifier) {
        titulo?.let {
            Texto(
                it, color = Colores.Texto2, estilo = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
            )
        }
        val forma = RoundedCornerShape(Formas.Grande)
        Column(Modifier.fillMaxWidth().clip(forma).translucido(forma), content = filas)
    }
}

/** La línea entre dos filas de un grupo, desde donde empieza el texto. */
@Composable
fun SeparadorAjustes(conIcono: Boolean = true) {
    HorizontalDivider(Modifier.padding(start = if (conIcono) 56.dp else 16.dp), color = LocalPaleta.current.borde)
}

/**
 * Una fila de Ajustes: el elemento de lista de Material 3 con su icono, el título en `bodyLarge` y el resumen en
 * `bodyMedium`, 48 dp de zona táctil como poco. [elegida] la marca (la abierta en el panel de la tablet). [final] va
 * a la derecha: por defecto la flecha si se puede tocar.
 */
@Composable
fun FilaAjuste(
    titulo: String,
    resumen: String? = null,
    @DrawableRes icono: Int? = null,
    elegida: Boolean = false,
    onClick: (() -> Unit)? = null,
    final: (@Composable () -> Unit)? = if (onClick != null) ({ Icono(Iconos.Ir, null, color = Colores.Texto3) }) else null,
    rolSeleccion: Boolean = false,
    /** Lo de la izquierda si no hay [icono] (el punto de color de Almacenamiento). */
    inicio: (@Composable () -> Unit)? = null,
    /** Cuántas líneas caben del resumen; más solo donde el texto explica algo que no puede cortarse. */
    lineasResumen: Int = 3,
    /**
     * Con algo ancho en [final] (lo elegido de un menú, un motivo): [final] va en el renglón del título y el resumen
     * debajo, a todo el ancho. Al lado, como en el elemento de lista de Material 3, el resumen se quedaba en una
     * columna estrecha y alta en un móvil de 360 dp, y más con el texto en Muy grande.
     */
    valorArriba: Boolean = false,
) {
    val p = LocalPaleta.current
    val pulsable = when {
        onClick == null -> Modifier
        rolSeleccion -> Modifier.selectable(selected = elegida, role = Role.Tab, onClick = onClick)
        else -> Modifier.clickable(role = Role.Button, onClick = onClick)
    }
    if (valorArriba) {
        val delante = icono?.let { { Icono(it, null, color = Colores.Texto2) } } ?: inicio
        Row(
            Modifier.fillMaxWidth().background(if (elegida) p.elegido.copy(alpha = 0.10f) else Color.Transparent).then(pulsable)
                .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = if (resumen == null) 8.dp else 10.dp),
            verticalAlignment = if (resumen == null) Alignment.CenterVertically else Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Lo de delante, a la altura del primer renglón del título.
            delante?.let { Box(Modifier.heightIn(min = 24.dp), contentAlignment = Alignment.Center) { it() } }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                TituloYValor(titulo = { Texto(titulo, estilo = MaterialTheme.typography.bodyLarge, maxLines = 2) }, valor = final)
                resumen?.let { Texto(it, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, maxLines = lineasResumen) }
            }
        }
        return
    }
    ListItem(
        headlineContent = { Texto(titulo, estilo = MaterialTheme.typography.bodyLarge, maxLines = 2) },
        supportingContent = resumen?.let { { Texto(it, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, maxLines = lineasResumen) } },
        leadingContent = icono?.let { { Icono(it, null, color = Colores.Texto2) } } ?: inicio,
        trailingContent = final,
        colors = ListItemDefaults.colors(containerColor = if (elegida) p.elegido.copy(alpha = 0.10f) else Color.Transparent),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).then(pulsable),
    )
}

/**
 * El renglón de arriba de una fila con [valor]: el valor ocupa lo suyo, sin pasar de algo más de la mitad, y el título
 * se queda el resto. Los dos, centrados en vertical.
 */
@Composable
private fun TituloYValor(titulo: @Composable () -> Unit, valor: (@Composable () -> Unit)?) {
    Layout(
        content = {
            Box { titulo() }
            Box { valor?.invoke() }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { medibles, limites ->
        val suelto = limites.copy(minWidth = 0, minHeight = 0)
        val hueco = 16.dp.roundToPx()
        val ancho = limites.maxWidth
        val detras = medibles[1].measure(suelto.copy(maxWidth = (ancho * PARTE_DEL_VALOR).toInt()))
        val ocupado = if (detras.width > 0) detras.width + hueco else 0
        val texto = medibles[0].measure(suelto.copy(maxWidth = (ancho - ocupado).coerceAtLeast(0)))
        val alto = maxOf(texto.height, detras.height)
        layout(ancho, alto) {
            texto.placeRelative(0, (alto - texto.height) / 2)
            detras.placeRelative(ancho - detras.width, (alto - detras.height) / 2)
        }
    }
}

/** Lo más que ocupa el valor de una fila: el título se queda al menos con el resto. */
private const val PARTE_DEL_VALOR = 0.55f

/**
 * Una fila que se marca y, a la derecha, lleva botones de 48 dp ([botones]): la marca, el nombre y los botones pegados
 * al borde, para que al nombre le quede todo el ancho que hay. El nombre nunca se parte por dentro de una palabra
 * ([TextoSinPartir]). Sin marcar va apagada, sin dejar de leerse ni de poder tocarse; quien pone los [botones] los
 * apaga igual.
 */
@Composable
fun FilaMarcadaConBotones(titulo: String, marcada: Boolean, modifier: Modifier = Modifier, botones: @Composable () -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icono(Iconos.Hecho, null, color = if (marcada) LocalPaleta.current.elegido else Color.Transparent)
        TextoSinPartir(
            titulo, Modifier.weight(1f).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            color = if (marcada) Colores.Texto else Colores.Apagado, estilo = MaterialTheme.typography.bodyLarge, maxLines = 2,
        )
        botones()
    }
}

/** Una fila con interruptor: toda la fila lo cambia. */
@Composable
fun FilaInterruptor(titulo: String, resumen: String?, valor: Boolean, onCambio: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Texto(titulo, estilo = MaterialTheme.typography.bodyLarge, maxLines = 3) },
        supportingContent = resumen?.let { { Texto(it, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium) } },
        trailingContent = { Switch(checked = valor, onCheckedChange = null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = valor, role = Role.Switch, onValueChange = onCambio),
    )
}

/** La frase de explicación de arriba de una pantalla de detalle (como mucho una). */
@Composable
fun ExplicacionAjustes(texto: String) {
    Texto(
        texto, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}
