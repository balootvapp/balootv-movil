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
import app.balootv.cerebro.reproduccion.ClienteOpenSubtitles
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

    @Provides @Singleton
    fun openSubtitles(@Named("fuentes") http: OkHttpClient) = ClienteOpenSubtitles(http, agente = AGENTE)

    @Provides @Singleton
    fun introDb(@Named("fuentes") http: OkHttpClient) = ClienteIntroDb(http, agente = AGENTE)

    /** Una para toda la app: su caché dura mientras está abierta. */
    @Provides @Singleton
    fun saltosAnime(@Named("fuentes") http: OkHttpClient) = SaltosAnime(http, agente = AGENTE)

    @Provides @Singleton
    fun cuentaServicio(@Named("fuentes") http: OkHttpClient) = CuentaServicio(http, AGENTE)
}
