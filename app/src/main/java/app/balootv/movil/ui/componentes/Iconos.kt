package app.balootv.movil.ui.componentes

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.balootv.movil.R
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.TemaBalooTV

/** Iconos de Material Symbols Rounded, trazo 400 y sin relleno, copiados como vectores en `res/drawable/ic_*.xml`. */
object Iconos {
    @DrawableRes val Inicio = R.drawable.ic_home
    @DrawableRes val Catalogo = R.drawable.ic_movie
    @DrawableRes val MiLista = R.drawable.ic_bookmark
    @DrawableRes val Ajustes = R.drawable.ic_settings
    @DrawableRes val Atras = R.drawable.ic_arrow_back
    @DrawableRes val Hecho = R.drawable.ic_check
    @DrawableRes val Cerrar = R.drawable.ic_close
    @DrawableRes val Buscar = R.drawable.ic_search
    @DrawableRes val Mas = R.drawable.ic_more_horiz
    @DrawableRes val Desplegar = R.drawable.ic_expand_more
    @DrawableRes val Ir = R.drawable.ic_chevron_right

    // La lista de Ajustes.
    @DrawableRes val Cuenta = R.drawable.ic_account_circle
    @DrawableRes val Servicios = R.drawable.ic_cloud
    @DrawableRes val Fuentes = R.drawable.ic_extension
    @DrawableRes val Idioma = R.drawable.ic_language
    @DrawableRes val CatalogoAjustes = R.drawable.ic_video_library
    @DrawableRes val Avanzada = R.drawable.ic_tune
    @DrawableRes val Info = R.drawable.ic_info
    @DrawableRes val Almacenamiento = R.drawable.ic_hard_drive

    // El vocabulario de iconos, el mismo símbolo que en la tele.
    @DrawableRes val Escena = R.drawable.ic_hourglass_bottom
    @DrawableRes val Termina = R.drawable.ic_sports_score
    @DrawableRes val Siguiente = R.drawable.ic_skip_next
    @DrawableRes val Apuntar = R.drawable.ic_bookmark_add
    @DrawableRes val Apuntada = R.drawable.ic_bookmark_added
    @DrawableRes val Estrella = R.drawable.ic_star_fill
    @DrawableRes val Sale = R.drawable.ic_event

    // Relleno al elegir, en la barra de navegación (Cristal §7).
    @DrawableRes val InicioRelleno = R.drawable.ic_home_fill
    @DrawableRes val CatalogoRelleno = R.drawable.ic_movie_fill
    @DrawableRes val MiListaRelleno = R.drawable.ic_bookmark_fill
    @DrawableRes val DescargasRelleno = R.drawable.ic_download_fill

    // Los botones de la ficha que se encienden: de contorno por hacer, rellenos ya hechos.
    @DrawableRes val Visto = R.drawable.ic_check_circle
    @DrawableRes val VistoRelleno = R.drawable.ic_check_circle_fill

    // Reproducir y descargar.
    @DrawableRes val Descargas = R.drawable.ic_download
    @DrawableRes val Descargado = R.drawable.ic_download_done
    @DrawableRes val Reproducir = R.drawable.ic_play_arrow
    @DrawableRes val Pausa = R.drawable.ic_pause
    @DrawableRes val Atrasar = R.drawable.ic_replay_10
    @DrawableRes val Adelantar = R.drawable.ic_forward_10
    @DrawableRes val Bloquear = R.drawable.ic_lock
    @DrawableRes val Desbloquear = R.drawable.ic_lock_open
    @DrawableRes val Subtitulos = R.drawable.ic_subtitles
    @DrawableRes val Audio = R.drawable.ic_music_note
    @DrawableRes val Imagen = R.drawable.ic_fit_screen
    @DrawableRes val CambiarFuente = R.drawable.ic_swap_horiz
    @DrawableRes val Borrar = R.drawable.ic_delete
    @DrawableRes val Brillo = R.drawable.ic_light_mode
    @DrawableRes val Volumen = R.drawable.ic_volume_up
    @DrawableRes val Error = R.drawable.ic_error
    @DrawableRes val Reintentar = R.drawable.ic_refresh
}

/** Un icono del juego de [Iconos]; [descripcion] es lo que lee TalkBack (`null` si es decorativo). */
@Composable
fun Icono(
    @DrawableRes id: Int,
    descripcion: String?,
    modifier: Modifier = Modifier,
    color: Color = Colores.Texto,
    tamano: Dp = 24.dp,
) {
    Icon(painterResource(id), contentDescription = descripcion, modifier = modifier.size(tamano), tint = color)
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10)
@Composable
private fun VistaIconos() = TemaBalooTV {
    Row(Modifier.padding(16.dp)) {
        listOf(
            Iconos.Inicio, Iconos.Catalogo, Iconos.MiLista, Iconos.Buscar, Iconos.Ajustes,
            Iconos.Atras, Iconos.Hecho, Iconos.Cerrar,
        ).forEach { Icono(it, null, Modifier.padding(4.dp)) }
    }
}
