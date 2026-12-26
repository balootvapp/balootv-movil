package app.balootv.movil.ui.lista

import app.balootv.movil.dominio.Servicio
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo

/** Los textos de Mi lista, puros para probarlos en JVM. */

/** Lo que lee TalkBack de un cartel: «Adolescencia, 2025, vista» y, si aún no subió, «sin subir a tu cuenta». */
fun descripcionCartel(titulo: Titulo, pie: String?, sinSubir: Boolean = false): String =
    listOfNotNull(
        titulo.titulo,
        titulo.anio?.toString(),
        // Lo del pie que ya se ha dicho (el año, en la pantalla de una persona) no se repite.
        pie?.split(" · ")?.filter { it != titulo.anio?.toString() }?.takeIf { it.isNotEmpty() }
            ?.joinToString(", ")?.replaceFirstChar { it.lowercase() },
        "sin subir a tu cuenta".takeIf { sinSubir },
    ).joinToString(", ")

/** La cuota diaria de SIMKL agotada (500 peticiones al día, sumando todas las apps de la cuenta). */
const val CUOTA_SIMKL = "SIMKL ha llegado a su límite de hoy. Mañana se pone al día solo."

/** La banda de lo que no sube por el límite del servicio. */
fun bandaLimite(servicio: Servicio): String = when (servicio) {
    Servicio.TRAKT -> "Trakt no admite más (límite de la cuenta gratis)"
    Servicio.SIMKL -> "SIMKL no admite más por hoy (límite diario)"
}

/** Una banda de aviso de Mi lista: su [clave] en la lista, lo que dice y si lleva «Reintentar». */
data class BandaLista(val clave: String, val texto: String, val reintentar: Boolean = false)

/**
 * Las bandas de arriba de Mi lista: el [aviso] de la lectura y la de lo que no ha subido por el límite ([bloqueadas]).
 * Con SIMKL en su límite diario las dos decían lo mismo, y «Reintentar» no puede servir hasta mañana y gasta otra
 * petición: queda una sola, la del aviso, sin botón. Mañana, cuando la lectura ya no dé el límite, vuelve la de
 * «Reintentar» para lo que quedó sin subir.
 */
fun bandasDeLista(aviso: String?, bloqueadas: Int, servicio: Servicio): List<BandaLista> = buildList {
    if (aviso != null) add(BandaLista("aviso", aviso))
    if (bloqueadas > 0 && aviso != CUOTA_SIMKL) add(BandaLista("limite", bandaLimite(servicio), reintentar = true))
}

/** «Serie · 2025 · 5 temporadas» o «Película · 1999 · 2 h 16 min», con lo que se sepa. Las series, como en la tele. */
fun metaTitulo(titulo: Titulo, conDuracion: Boolean = true): String {
    val tipo = if (titulo.tipo == Tipo.SERIE) "Serie" else "Película"
    val medida = when (titulo.tipo) {
        Tipo.SERIE -> titulo.temporadas?.takeIf { it > 0 }?.let { if (it == 1) "1 temporada" else "$it temporadas" }
        Tipo.PELICULA -> titulo.duracionMin?.takeIf { conDuracion }?.let(::duracion)
    }
    return listOfNotNull(tipo, titulo.anio?.toString(), medida).joinToString(" · ")
}

private fun duracion(minutos: Int): String {
    val horas = minutos / 60
    val resto = minutos % 60
    return when {
        horas == 0 -> "$resto min"
        resto == 0 -> "$horas h"
        else -> "$horas h $resto min"
    }
}
