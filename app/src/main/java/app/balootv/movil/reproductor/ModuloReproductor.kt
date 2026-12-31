package app.balootv.movil.reproductor

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import app.balootv.cerebro.MotorFuentes
import app.balootv.cerebro.addons.ClienteAddons
import app.balootv.cerebro.addons.FuentesUsuario
import app.balootv.cerebro.reproduccion.ClienteIntroDb
import app.balootv.cerebro.reproduccion.SaltosAnime
import app.balootv.cerebro.reproduccion.ClienteSubtitulos
import app.balootv.movil.preferencias.AlmacenPreferencias
import app.balootv.cerebro.servicio.CuentaServicio
import app.balootv.cerebro.servicio.Resolutor
import app.balootv.movil.BuildConfig
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton

/** El cerebro (`:cerebro`) en Hilt: un cliente HTTP para fuentes y el servicio, y otro, sin límite de tiempo, para el vídeo. */
@Module
@InstallIn(SingletonComponent::class)
object ModuloReproductor {

    val AGENTE = "BalooTV-movil/${BuildConfig.VERSION_NAME}"

    @Provides @Singleton @Named("fuentes")
    fun clienteFuentes(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    /** El del vídeo: sin `callTimeout` (una película entera es una sola petición). */
    @Provides @Singleton @Named("video")
    fun clienteVideo(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    @Provides @Singleton
    fun resolutor(@Named("fuentes") http: OkHttpClient, clave: ClaveServicio): Resolutor =
        Resolutor(http, AGENTE) { clave.actual().servicio.nombre }

    @Provides @Singleton
    fun motorFuentes(
        @Named("fuentes") http: OkHttpClient, resolutor: Resolutor, clave: ClaveServicio, fuentes: AlmacenFuentes,
    ): MotorFuentes =
        MotorFuentes(ClienteAddons(http, AGENTE), resolutor, servicios = { clave.actuales().orden }) {
            FuentesUsuario.para(fuentes.actuales(), clave.actuales())
        }

    /** Pregunta a las fuentes de subtítulos que haya en Ajustes en cada búsqueda. */
    @Provides @Singleton
    fun clienteSubtitulos(@Named("fuentes") http: OkHttpClient, preferencias: AlmacenPreferencias) =
        ClienteSubtitulos(http, agente = AGENTE, fuentes = { preferencias.fuentesSubtitulos() })

    @Provides @Singleton
    fun introDb(@Named("fuentes") http: OkHttpClient) = ClienteIntroDb(http, agente = AGENTE)

    /** Una para toda la app: su caché dura mientras está abierta. */
    @Provides @Singleton
    fun saltosAnime(@Named("fuentes") http: OkHttpClient) = SaltosAnime(http, agente = AGENTE)

    /** Los enlaces apartados, en los datos de la app; se leen al crearse, antes de la primera búsqueda. */
    @Provides @Singleton
    fun listaNegra(@dagger.hilt.android.qualifiers.ApplicationContext contexto: android.content.Context) =
        app.balootv.cerebro.fuentes.AlmacenListaNegra(contexto.filesDir).also { it.cargar() }

    /** El audio y los subtítulos elegidos a mano en cada serie, en los datos de la app. */
    @Provides @Singleton
    fun pistasRecordadas(@dagger.hilt.android.qualifiers.ApplicationContext contexto: android.content.Context) =
        app.balootv.cerebro.reproduccion.AlmacenPistas(contexto.filesDir)

    /** Los subtítulos adelantados o retrasados a mano, en los datos de la app. */
    @Provides @Singleton
    fun retrasosDeSubtitulos(@dagger.hilt.android.qualifiers.ApplicationContext contexto: android.content.Context) =
        app.balootv.cerebro.reproduccion.RetrasosDeSubtitulos(contexto.filesDir)

    /** El enlace elegido a mano en cada película o episodio, cifrado porque su dirección puede llevar la clave de la persona. */
    @Provides @Singleton
    fun enlacesElegidos(
        @dagger.hilt.android.qualifiers.ApplicationContext contexto: android.content.Context, cifrador: app.balootv.movil.trakt.Cifrador,
    ): app.balootv.cerebro.reproduccion.EnlacesElegidos {
        val fichero = java.io.File(contexto.filesDir, "enlaces-elegidos.bin")
        return app.balootv.cerebro.reproduccion.EnlacesElegidos(
            leer = { fichero.takeIf { it.exists() }?.let { cifrador.descifrar(it.readBytes()) } },
            escribir = { fichero.writeBytes(cifrador.cifrar(it)) },
        )
    }

    @Provides @Singleton
    fun cuentaServicio(@Named("fuentes") http: OkHttpClient) = CuentaServicio(http, AGENTE)
}
