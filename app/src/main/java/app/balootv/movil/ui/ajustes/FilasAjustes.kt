package app.balootv.movil.ui.ajustes

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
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
) {
    val p = LocalPaleta.current
    val pulsable = when {
        onClick == null -> Modifier
        rolSeleccion -> Modifier.selectable(selected = elegida, role = Role.Tab, onClick = onClick)
        else -> Modifier.clickable(role = Role.Button, onClick = onClick)
    }
    ListItem(
        headlineContent = { Texto(titulo, estilo = MaterialTheme.typography.bodyLarge, maxLines = 2) },
        supportingContent = resumen?.let { { Texto(it, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, maxLines = 3) } },
        leadingContent = icono?.let { { Icono(it, null, color = Colores.Texto2) } } ?: inicio,
        trailingContent = final,
        colors = ListItemDefaults.colors(containerColor = if (elegida) p.elegido.copy(alpha = 0.10f) else Color.Transparent),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).then(pulsable),
    )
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

/** Una opción de una lista de una sola elección (calidad y audio del anime): la elegida, con la marca. */
@Composable
fun FilaOpcion(titulo: String, elegida: Boolean, onClick: () -> Unit, resumen: String? = null) {
    ListItem(
        headlineContent = { Texto(titulo, estilo = MaterialTheme.typography.bodyLarge) },
        supportingContent = resumen?.let { { Texto(it, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium) } },
        trailingContent = if (elegida) ({ Icono(Iconos.Hecho, null, color = Colores.Texto) }) else null,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .selectable(selected = elegida, role = Role.RadioButton, onClick = onClick),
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
