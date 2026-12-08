package com.jeffersonbatista.finanzas.dominio

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

private val FORMATO = DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US))
private val FORMATO_ENTERO = DecimalFormat("#,##0", DecimalFormatSymbols(Locale.US))

/** 123456 -> "RD$1,234.56"; sin decimales si son ,00 y `compacto`. */
fun pesos(centavos: Long, moneda: String = "DOP", compacto: Boolean = false): String {
    val simbolo = if (moneda == "USD") "US$" else "RD$"
    val valor = BigDecimal.valueOf(centavos).movePointLeft(2)
    val signo = if (centavos < 0) "-" else ""
    val abs = valor.abs()
    val texto = if (compacto && centavos % 100 == 0L) FORMATO_ENTERO.format(abs) else FORMATO.format(abs)
    return "$signo$simbolo$texto"
}

/** "1,234.5" -> 123450. Acepta coma de miles y punto decimal. Devuelve null si no es válido. */
fun aCentavos(texto: String): Long? {
    val limpio = texto.trim().replace(",", "").replace("RD$", "").replace("US$", "").replace("$", "")
    if (!Regex("\\d+(\\.\\d{1,2})?").matches(limpio)) return null
    return BigDecimal(limpio).movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()
}

fun centavosEnPesos(c: Long?): String =
    if (c == null) "" else BigDecimal.valueOf(c).movePointLeft(2).stripTrailingZeros().toPlainString()
