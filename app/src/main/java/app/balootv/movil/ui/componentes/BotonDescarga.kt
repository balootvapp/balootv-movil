package app.balootv.movil.ui.componentes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.descargas.Descarga
import app.balootv.movil.descargas.EstadoDescarga

/**
 * El botón de descargar de la ficha y de cada episodio. Sin descarga: la flecha (descargar). En cola o bajando: el
 * aro con lo que lleva. En pausa o fallida: la flecha otra vez (seguir). Descargada: el ✓, y tocarlo la reproduce
 * desde el móvil.
 */
@Composable
fun BotonDescarga(
    descarga: Descarga?,
    que: String,
    onDescargar: () -> Unit,
    onVer: () -> Unit,
    modifier: Modifier = Modifier,
    tamano: Dp = 40.dp,
) {
    val estado = descarga?.estado
    val bajando = estado == EstadoDescarga.EN_COLA || estado == EstadoDescarga.BAJANDO
    FilledTonalIconButton(
        onClick = { if (estado == EstadoDescarga.COMPLETA) onVer() else if (!bajando) onDescargar() },
        modifier = modifier.size(tamano),
    ) {
        when {
            estado == EstadoDescarga.COMPLETA ->
                Icono(Iconos.Descargado, Frases.descargas.yaDescargado(que), color = LocalContentColor.current, tamano = 22.dp)
            bajando -> Box(contentAlignment = Alignment.Center) {
                val p = descarga?.progreso
                val aro = Modifier.size(tamano - 12.dp)
                if (p != null && p > 0f) CircularProgressIndicator(progress = { p }, modifier = aro, strokeWidth = 2.5.dp)
                else CircularProgressIndicator(aro, strokeWidth = 2.5.dp)
                Icono(Iconos.Descargas, Frases.descargas.descargando(que), color = LocalContentColor.current, tamano = 14.dp)
            }
            estado == EstadoDescarga.PAUSADA ->
                Icono(Iconos.Descargas, Frases.descargas.seguirCon(que), color = LocalContentColor.current, tamano = 22.dp)
            // Fallida: en rojo, y tocarla lo vuelve a intentar (la causa está en Descargas).
            estado == EstadoDescarga.FALLIDA ->
                Icono(Iconos.Error, Frases.descargas.reintentarCon(que), color = MaterialTheme.colorScheme.error, tamano = 22.dp)
            else -> Icono(Iconos.Descargas, Frases.descargas.descargar(que), color = LocalContentColor.current, tamano = 22.dp)
        }
    }
}
