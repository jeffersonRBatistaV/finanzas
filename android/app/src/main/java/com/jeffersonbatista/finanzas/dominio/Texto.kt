package com.jeffersonbatista.finanzas.dominio

import java.text.Normalizer

private val NO_ALFANUM = Regex("[^A-Z0-9]+")
private val PASARELA = Regex("^(PAYPAL|PP|DLO|SQ|SP)\\s+")
private val ACENTOS = Regex("\\p{M}+")

/** Mayúsculas, sin acentos, un espacio entre palabras: "Uber*Eats " -> "UBER EATS". */
fun normalizar(texto: String): String {
    val sinAcentos = ACENTOS.replace(Normalizer.normalize(texto, Normalizer.Form.NFKD), "")
    return NO_ALFANUM.replace(sinAcentos.uppercase(), " ").trim()
}

/** "1 gasto", "3 gastos". */
fun plural(n: Int, uno: String, varios: String): String = "$n ${if (n == 1) uno else varios}"

fun sinPasarela(normalizado: String): String = PASARELA.replace(normalizado, "")

fun esPaypal(texto: String): Boolean = normalizar(texto).startsWith("PAYPAL")

/** "SHELL AV. LUPERON" -> "Shell Av. Luperon". Solo para mostrar: los bancos gritan. Lo que ya trae minúsculas no se toca. */
fun nombreComercio(texto: String): String {
    if (texto.any { it.isLowerCase() } || texto.count { it.isLetter() } <= 3) return texto
    return buildString {
        var empieza = true
        for (c in texto.lowercase()) {
            append(if (empieza) c.uppercaseChar() else c)
            empieza = !c.isLetterOrDigit() && c != '\''
        }
    }
}
