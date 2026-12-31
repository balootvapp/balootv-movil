package app.balootv.movil.ui.componentes

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas

/**
 * Campo de texto del tema (`OutlinedTextField` de M3, a 16 sp): borde de la paleta, y el de luz al enfocarlo. Con
 * [icono], a la izquierda (la lupa de Buscar); con [onLimpiar], la ✕ que borra lo escrito. Con [lineas] mayor que 1, admite varias (las fuentes, una por línea).
 */
@Composable
fun Campo(
    valor: String,
    onValor: (String) -> Unit,
    sugerencia: String,
    modifier: Modifier = Modifier,
    @DrawableRes icono: Int? = null,
    imeAction: ImeAction = ImeAction.Done,
    capitalizacion: KeyboardCapitalization = KeyboardCapitalization.Words,
    teclado: KeyboardType = KeyboardType.Text,
    lineas: Int = 1,
    oculto: VisualTransformation = VisualTransformation.None,
    onListo: () -> Unit = {},
    /** Con algo escrito, la ✕ a la derecha que lo borra (Buscar). */
    onLimpiar: (() -> Unit)? = null,
) {
    OutlinedTextField(
        value = valor,
        onValueChange = onValor,
        modifier = modifier.fillMaxWidth(),
        singleLine = lineas == 1,
        minLines = lineas,
        maxLines = if (lineas == 1) 1 else lineas * 2,
        textStyle = MaterialTheme.typography.bodyLarge,
        placeholder = { Text(sugerencia, maxLines = lineas) },
        leadingIcon = icono?.let { { Icono(it, null, color = Colores.Texto2, tamano = 20.dp) } },
        trailingIcon = onLimpiar?.takeIf { valor.isNotEmpty() }?.let { limpiar ->
            { IconButton(limpiar) { Icono(Iconos.Cerrar, Frases.buscar.borrarElTexto, color = Colores.Texto2, tamano = 20.dp) } }
        },
        shape = RoundedCornerShape(Formas.Grande),
        visualTransformation = oculto,
        keyboardOptions = KeyboardOptions(
            capitalization = capitalizacion,
            keyboardType = teclado,
            imeAction = if (lineas == 1) imeAction else ImeAction.Default,
            autoCorrectEnabled = teclado == KeyboardType.Text,
        ),
        keyboardActions = KeyboardActions(onDone = { onListo() }, onSearch = { onListo() }),
    )
}
