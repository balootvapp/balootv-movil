package app.balootv.movil.trakt

import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import com.squareup.moshi.JsonDataException
import app.balootv.movil.dominio.Limites
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.trakt.dto.TraktDeviceCodeRequestDto
import app.balootv.movil.trakt.dto.TraktDeviceTokenRequestDto
import app.balootv.movil.trakt.dto.TraktTokenResponseDto
import app.balootv.movil.trakt.dto.aLimites
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant

sealed interface EstadoVinculacion {
    data object Inactiva : EstadoVinculacion

    /**
     * El servicio espera que se escriba [codigo] en [url] antes de [caducaEn]; se le pregunta cada [intervaloS] segundos.
     * [abrir] es lo que abre el botón (SIMKL da una dirección con el código ya puesto).
     */
    data class Esperando(
        val codigo: String,
        val url: String,
        val caducaEn: Instant,
        val intervaloS: Int,
        val abrir: String = url,
    ) : EstadoVinculacion

    data class Vinculada(val usuario: String) : EstadoVinculacion

    data class Error(val escrito: Escrito) : EstadoVinculacion {
        constructor(mensaje: String) : this(Escrito.fijo(mensaje))

        val mensaje: String get() = escrito.texto
    }
}

/** Si la espera vale todavía: pidiendo el código, o con uno en pantalla que no ha caducado. */
internal fun EstadoVinculacion.sigueEsperando(trabajo: Job?, ahora: Instant): Boolean = trabajo?.isActive == true && when (this) {
    EstadoVinculacion.Inactiva -> true
    is EstadoVinculacion.Esperando -> ahora.isBefore(caducaEn)
    is EstadoVinculacion.Vinculada, is EstadoVinculacion.Error -> false
}

/**
 * Vinculación por código de dispositivo, exactamente como la tele (`TraktAuthService.kt`): `oauth/device/code` con el
 * `client_id`, y `oauth/device/token` cada `interval` segundos con el secreto vacío. 400 es «aún no»; 429 suma 5 s al
 * intervalo, con tope de 60. Con el token, `users/settings` da el usuario y los límites y la sesión queda guardada.
 */
class Vinculacion(
    private val api: TraktOauthApi,
    private val almacen: AlmacenSesion,
    private val reloj: Reloj,
    private val clientId: String,
    private val scope: CoroutineScope,
    /**
     * Con la sesión ya guardada: lo de otra cuenta se descarta (y se dice cuánto) y lo que quede se sube. Si falla, la
     * vinculación vale igual.
     */
    private val alVincular: suspend (usuario: String) -> Unit = {},
) {
    private val _estado = MutableStateFlow<EstadoVinculacion>(EstadoVinculacion.Inactiva)
    val estado: StateFlow<EstadoVinculacion> = _estado.asStateFlow()

    private var trabajo: Job? = null

    /** El trabajo que está guardando la sesión nueva, que ya no se corta; null si ninguno. */
    private var guardando: Job? = null

    /** Al entrar en la pantalla: con una espera viva se queda con su código; si no, pide uno. */
    fun abrir() {
        if (!estado.value.sigueEsperando(trabajo, reloj.ahora())) empezar()
    }

    /** Pide un código nuevo y empieza a sondear; si ya había una vinculación en marcha, la sustituye. */
    fun empezar() {
        cancelar()
        trabajo = scope.launch { vincular() }
    }

    fun cancelar() {
        trabajo?.cancel()
        trabajo = null
        _estado.value = EstadoVinculacion.Inactiva
    }

    /**
     * Como [cancelar], pero espera a que acabe lo que se estuviera guardando: si no, la sesión recién llegada volvería
     * después de borrarla. A una pregunta en marcha no se la espera: con la red lenta tardaría medio minuto.
     */
    suspend fun cancelarYEsperar() {
        val aMedioGuardar = guardando
        cancelar()
        aMedioGuardar?.join()
    }

    suspend fun desvincular() {
        cancelarYEsperar()
        almacen.borrar()
    }

    private suspend fun vincular() {
        val codigo = try {
            api.pedirCodigo(TraktDeviceCodeRequestDto(clientId))
        } catch (e: IOException) {
            return fallar(SIN_RED)
        } catch (e: JsonDataException) {
            return fallar(RARA)
        }
        val cuerpo = codigo.body()
        if (!codigo.isSuccessful || cuerpo == null) {
            return fallar(if (codigo.code() == 429) DEMASIADOS_CODIGOS else Escrito { Frases.cuentas.sinCodigoError("Trakt", codigo.code()) })
        }
        var esperando = EstadoVinculacion.Esperando(
            codigo = cuerpo.userCode,
            url = cuerpo.verificationUrl,
            caducaEn = reloj.ahora().plusSeconds(cuerpo.expiresIn.toLong()),
            intervaloS = cuerpo.interval,
        )
        _estado.value = esperando

        while (true) {
            delay(esperando.intervaloS * 1_000L)
            if (!reloj.ahora().isBefore(esperando.caducaEn)) return fallar(MENSAJES.getValue(410))
            val token = try {
                api.pedirToken(TraktDeviceTokenRequestDto(code = cuerpo.deviceCode, clientId = clientId))
            } catch (e: IOException) {
                continue // Sin red un momento: se vuelve a preguntar en el siguiente intervalo, como la tele.
            } catch (e: JsonDataException) {
                return fallar(RARA)
            }
            val sesion = token.body()
            when {
                token.isSuccessful && sesion != null -> return terminar(sesion)
                token.code() == 400 -> Unit
                token.code() == 429 -> {
                    esperando = esperando.copy(intervaloS = (esperando.intervaloS + 5).coerceAtMost(60))
                    _estado.value = esperando
                }
                else -> return fallar(MENSAJES[token.code()] ?: Escrito { Frases.cuentas.respondioConErrorAlVincular("Trakt", token.code()) })
            }
        }
    }

    /** Lee el usuario y los límites con el token recién dado y guarda la sesión. Sin ajustes, la sesión vale igual. */
    private suspend fun terminar(token: TraktTokenResponseDto) {
        val ajustes = try {
            api.ajustesUsuario("Bearer ${token.accessToken}").takeIf { it.isSuccessful }?.body()
        } catch (e: IOException) {
            null
        } catch (e: JsonDataException) {
            null
        }
        val usuario = ajustes?.user?.username.orEmpty()
        // Entero o nada: cortado a medias se quedaría sin sesión, o con la de los dos servicios.
        val este = currentCoroutineContext().job
        este.ensureActive()
        guardando = este
        try {
            withContext(NonCancellable) { guardar(token, usuario, ajustes?.limits?.aLimites()) }
        } finally {
            guardando = null
        }
        este.ensureActive()
        _estado.value = EstadoVinculacion.Vinculada(usuario)
    }

    private suspend fun guardar(token: TraktTokenResponseDto, usuario: String, limites: Limites?) {
        // Empieza de cero: tras una sesión caducada se puede vincular otra cuenta, y lo guardado sería de la anterior.
        almacen.borrar()
        almacen.guardar(
            SesionTrakt(
                accessToken = token.accessToken,
                refreshToken = token.refreshToken,
                caducaEn = Instant.ofEpochSecond(token.createdAt + token.expiresIn),
                usuario = usuario,
            ),
        )
        limites?.let { almacen.guardarLimites(it) }
        try {
            alVincular(usuario)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Se descartará o subirá en la siguiente subida.
        }
    }

    private fun fallar(mensaje: Escrito) {
        _estado.value = EstadoVinculacion.Error(mensaje)
    }

    private companion object {
        val SIN_RED = Escrito { Frases.cuentas.sinConexionIntentalo("Trakt") }
        val RARA = Escrito { Frases.cuentas.traktRara }
        val DEMASIADOS_CODIGOS = Escrito { Frases.cuentas.traktDemasiadosCodigos }
        val MENSAJES = mapOf(
            404 to Escrito { Frases.cuentas.traktNoReconoce },
            409 to Escrito { Frases.cuentas.codigoUsado },
            410 to Escrito { Frases.cuentas.codigoCaducadoPideOtro },
            418 to Escrito { Frases.cuentas.traktRechazada },
        )
    }
}
