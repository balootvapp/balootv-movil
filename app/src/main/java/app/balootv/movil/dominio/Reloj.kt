package app.balootv.movil.dominio

import java.time.Instant
import javax.inject.Inject

/** La hora de ahora, inyectable para que las pruebas la fijen. */
interface Reloj {
    fun ahora(): Instant
}

class RelojSistema @Inject constructor() : Reloj {
    override fun ahora(): Instant = Instant.now()
}
