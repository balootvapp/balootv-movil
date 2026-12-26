package app.balootv.movil.trakt

import com.squareup.moshi.JsonDataException
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.trakt.dto.TraktRefreshTokenRequestDto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import java.io.IOException
import java.time.Duration
import java.time.Instant

/** Las cabeceras de todas las peticiones a Trakt, con sesión o sin ella. */
class CabecerasTrakt(private val clientId: String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response = chain.proceed(
        chain.request().newBuilder()
            .header("trakt-api-version", "2")
            .header("trakt-api-key", clientId)
            .header("Content-Type", "application/json")
            .build(),
    )
}

/**
 * La sesión en el cliente de `TraktApi`. [interceptor] pone `Authorization` y, si el token caduca en menos de 5
 * minutos, lo renueva antes de pedir. Ante un 401, [authenticate] renueva **una sola vez** aunque fallen varias
 * peticiones a la vez: bajo el mutex comprueba si otra ya trajo un token nuevo y, si es así, repite con él.
 * Si Trakt rechaza la renovación, la sesión queda caducada («Vuelve a vincular Trakt») y no se vuelve a intentar.
 *
 * La renovación es una llamada síncrona del cliente OAuth (sin autenticador): no espera un hueco en el `Dispatcher`
 * de OkHttp, que podría estar lleno de peticiones paradas aquí.
 */
class AutenticadorTrakt(
    private val almacen: AlmacenSesion,
    private val oauth: TraktOauthApi,
    private val clientId: String,
    private val redirectUri: String,
    private val reloj: Reloj,
) : Authenticator {

    private val mutex = Mutex()

    val interceptor = Interceptor { chain ->
        val token = runBlocking { tokenParaPedir() }
        val peticion = chain.request().newBuilder()
        if (token != null) peticion.header("Authorization", "Bearer $token")
        chain.proceed(peticion.build())
    }

    override fun authenticate(route: Route?, response: Response): Request? {
        // Ya se repitió una vez con un token nuevo y volvió a fallar: sin bucle.
        if (response.priorResponse != null) return null
        val usado = response.request.header("Authorization")?.removePrefix("Bearer ") ?: return null
        val nuevo = runBlocking { tokenTrasRechazo(usado) } ?: return null
        return response.request.newBuilder().header("Authorization", "Bearer $nuevo").build()
    }

    private suspend fun tokenParaPedir(): String? {
        val sesion = almacen.sesion.first() ?: return null
        if (!caducaPronto(sesion.caducaEn) || almacen.caducada.first()) return sesion.accessToken
        return mutex.withLock {
            val actual = almacen.sesion.first() ?: return@withLock null
            // Si no se pudo renovar, se pide con el de antes: el 401, si llega, lo resuelve el autenticador.
            if (caducaPronto(actual.caducaEn)) renovar(actual) ?: actual.accessToken else actual.accessToken
        }
    }

    private suspend fun tokenTrasRechazo(usado: String): String? = mutex.withLock {
        val actual = almacen.sesion.first() ?: return@withLock null
        when {
            actual.accessToken != usado -> actual.accessToken
            almacen.caducada.first() -> null
            else -> renovar(actual)
        }
    }

    /** El token nuevo, o `null` si no se pudo. Solo un rechazo de Trakt (400, 401, 403) caduca la sesión, como la tele. */
    private suspend fun renovar(sesion: SesionTrakt): String? {
        val respuesta = try {
            oauth.renovar(
                TraktRefreshTokenRequestDto(refreshToken = sesion.refreshToken, clientId = clientId, redirectUri = redirectUri),
            ).execute()
        } catch (e: IOException) {
            return null
        } catch (e: JsonDataException) {
            return null
        }
        val cuerpo = respuesta.body()
        if (!respuesta.isSuccessful || cuerpo == null) {
            if (respuesta.code() in RECHAZOS) almacen.marcarCaducada()
            return null
        }
        val nueva = sesion.copy(
            accessToken = cuerpo.accessToken,
            refreshToken = cuerpo.refreshToken,
            caducaEn = Instant.ofEpochSecond(cuerpo.createdAt + cuerpo.expiresIn),
        )
        // Mientras se renovaba, se pudo desvincular (o vincular otra cuenta): no se devuelve la sesión de antes.
        if (almacen.sesion.first()?.refreshToken != sesion.refreshToken) return null
        almacen.guardar(nueva)
        return nueva.accessToken
    }

    private fun caducaPronto(caducaEn: Instant) = Duration.between(reloj.ahora(), caducaEn) < ANTELACION

    private companion object {
        val ANTELACION: Duration = Duration.ofMinutes(5)
        val RECHAZOS = setOf(400, 401, 403)
    }
}
