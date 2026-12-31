package app.balootv.movil.ui.buscar

import app.balootv.cerebro.textos.Frases
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo

/**
 * «Serie · 2025» o «Película · 2026», bajo cada resultado: una búsqueda trae a la vez la serie y la película del mismo
 * nombre, y así se distinguen.
 */
fun tipoYAnio(titulo: Titulo): String =
    listOfNotNull(if (titulo.tipo == Tipo.SERIE) Frases.ficha.serie else Frases.ficha.pelicula, titulo.anio?.toString()).joinToString(" · ")
