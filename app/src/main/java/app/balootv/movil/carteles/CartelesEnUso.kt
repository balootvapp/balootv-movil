package app.balootv.movil.carteles

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.carteles.Avance
import app.balootv.cerebro.carteles.DatosCarteles
import app.balootv.cerebro.carteles.OpcionesCarteles
import app.balootv.cerebro.carteles.ProgresoEnCarteles
import app.balootv.cerebro.carteles.PuntoAMedias
import app.balootv.cerebro.carteles.TituloCartel
import app.balootv.cerebro.catalogo.TipoFila
import app.balootv.cerebro.nota.EstadoMdblist
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.trakt.RepositorioTrakt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * Lo que necesitan los carteles de toda la app (lo pone `MainActivity`): lo elegido en Ajustes › Catálogo › «Carteles»,
 * de dónde sale lo que llevan escrito y por dónde va cada título a medias.
 */
@Immutable
data class CartelesEnUso(
    val opciones: OpcionesCarteles = OpcionesCarteles.DE_FABRICA,
    val datos: DatosCarteles = SIN_DATOS,
    val avances: Map<String, Avance> = emptyMap(),
    /** Cómo va la clave de MDBList: al cambiar, los carteles vuelven a mirar qué webs pueden usar. */
    val mdblist: EstadoMdblist = EstadoMdblist.SIN_CLAVE,
) {
    val conClave: Boolean get() = mdblist != EstadoMdblist.SIN_CLAVE

    private companion object {
        val SIN_DATOS = DatosCarteles()
    }
}

val LocalCarteles = staticCompositionLocalOf { CartelesEnUso() }

/** Un ancho de cartel con «Tamaño de los carteles» aplicado. Los carteles pequeños (Buscar, las hojas) no lo usan. */
@Composable
@ReadOnlyComposable
fun Dp.conTamanoDeCartel(): Dp = LocalCarteles.current.opciones.tamano.ancho(value).dp

/**
 * El ancho de la tarjeta de «Seguir viendo», que crece como los carteles y nunca pasa del ancho de la pantalla menos
 * sus dos márgenes ([lado]).
 */
@Composable
@ReadOnlyComposable
fun anchoSeguirViendo(lado: Dp): Dp =
    LocalCarteles.current.opciones.tamano.anchoSeguir(ANCHO_SEGUIR_DP, LocalConfiguration.current.screenWidthDp - 2 * lado.value).dp

/** Lo que mide la tarjeta de «Seguir viendo» en Normal. */
const val ANCHO_SEGUIR_DP = 280f

/** Un título de la app, para su cartel; sin número de TMDB no se compone. */
fun Titulo.paraCartel(): TituloCartel? =
    ids.tmdb?.let { TituloCartel.de(if (tipo == Tipo.SERIE) TipoFila.SERIE else TipoFila.PELICULA, it, ids.imdb) }

/** Por dónde va cada título a medias de la cuenta, para la barra de progreso de los carteles; un mapa por cambio. */
class AvancesCarteles @Inject constructor(repo: RepositorioTrakt) {
    val avances: Flow<Map<String, Avance>> = repo.inicio().map { inicio ->
        ProgresoEnCarteles.de(
            inicio?.enCurso.orEmpty().mapNotNull { e ->
                val tmdb = e.titulo.ids.tmdb ?: return@mapNotNull null
                PuntoAMedias(
                    "tmdb:$tmdb", pelicula = e.titulo.tipo == Tipo.PELICULA, fraccion = e.progreso, aMedias = e.empezado(),
                    cuando = e.pausadoEn.toEpochMilli(), temporada = e.episodio?.temporada, episodio = e.episodio?.numero,
                )
            },
        )
    }.distinctUntilChanged().flowOn(Dispatchers.Default)
}
