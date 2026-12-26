package app.balootv.movil.trakt

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Trakt admite una escritura (`POST`, `PUT`, `DELETE`) por segundo: cada una sale como pronto [intervaloMs] después
 * de la anterior, esperando de verdad (el hilo de OkHttp duerme). Los `GET` pasan sin esperar. Uno por cliente: el
 * cerrojo pone en fila las escrituras que lleguen a la vez.
 */
class RitmoEscrituras(private val intervaloMs: Long = 1_000) : Interceptor {

    private val cerrojo = Any()
    private var ultimo: Long? = null // System.nanoTime() de la última escritura

    override fun intercept(chain: Interceptor.Chain): Response {
        if (chain.request().method != "GET") {
            synchronized(cerrojo) {
                ultimo?.let { antes ->
                    val esperaMs = intervaloMs - (System.nanoTime() - antes) / 1_000_000
                    if (esperaMs > 0) Thread.sleep(esperaMs)
                }
                ultimo = System.nanoTime()
            }
        }
        return chain.proceed(chain.request())
    }
}
