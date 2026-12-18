package app.balootv.movil.ui.componentes

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import app.balootv.movil.dominio.AccionTitulo
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Texto

/** Lo que se pregunta antes de algo que no tiene vuelta: [titulo] es la pregunta, [texto] lo que pasa y [si] el botón que lo hace. */
data class Pregunta(val titulo: String, val texto: String, val si: String)

/**
 * Quitar de lo visto una serie entera borra de la cuenta todos sus episodios vistos con sus fechas, y eso no se puede
 * deshacer desde la app: se pregunta antes, en la ficha y en las hojas.
 */
val PreguntaQuitarSerieVista = Pregunta(
    "¿Quitar toda la serie de lo visto?",
    "Se borra de tu cuenta lo visto de todos sus episodios, con sus fechas. No se puede deshacer.",
    "Quitar",
)

/** Marcar vista una serie entera escribe en la cuenta todos sus episodios emitidos: se pregunta antes en la ficha. */
val PreguntaMarcarSerieVista = Pregunta(
    "¿Marcar toda la serie como vista?",
    "Se marcan vistos en tu cuenta todos sus episodios emitidos.",
    "Marcar",
)

/** Lo que hay que preguntar antes de una acción de la hoja de un título; null si se hace al momento. */
fun preguntaAccion(accion: AccionTitulo): Pregunta? = when (accion) {
    AccionTitulo.MarcarSerieNoVista -> PreguntaQuitarSerieVista
    else -> null
}

/** El diálogo de la casa para una [Pregunta]: opaco, con la acción en blanco y «Cancelar» al lado. */
@Composable
fun DialogoConfirmar(pregunta: Pregunta, onSi: () -> Unit, onNo: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNo,
        confirmButton = { BotonPrincipal(pregunta.si, onSi) },
        dismissButton = { BotonSecundario("Cancelar", onNo) },
        title = { Texto(pregunta.titulo, estilo = MaterialTheme.typography.headlineSmall) },
        text = { Texto(pregunta.texto, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium) },
        containerColor = Colores.SuperficieAlta,
    )
}

@Preview
@Composable
private fun VistaDialogoConfirmar() = TemaBalooTV {
    DialogoConfirmar(PreguntaQuitarSerieVista, {}, {})
}
