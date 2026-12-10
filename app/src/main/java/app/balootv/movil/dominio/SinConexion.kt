package app.balootv.movil.dominio

import java.io.IOException

/** No se pudo hablar con el servicio (sin red, tiempo agotado o caído): quien llama tira de lo guardado. */
class SinConexion(causa: Throwable? = null) : IOException("Sin conexión", causa)
