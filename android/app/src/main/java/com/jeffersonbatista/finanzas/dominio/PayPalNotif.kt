package com.jeffersonbatista.finanzas.dominio

/**
 * Lee el texto de una notificación de la app de PayPal y saca monto, moneda y comercio.
 *
 * El formato exacto no está documentado, así que se aceptan varias formas
 * (español e inglés). Las notificaciones de dinero recibido se ignoran.
 * Los textos que no se entienden quedan en el registro de Ajustes para ajustar el parser.
 */
object PayPalNotif {
    const val PAQUETE = "com.paypal.android.p2pmobile"

    data class Pago(val montoCentavos: Long, val moneda: String, val comercio: String)

    private val RECIBIDO = Regex(
        "(recibi(ste|ó|o)|ha recibido|te envi(ó|o)|received|sent you|reembolso|refund)",
        RegexOption.IGNORE_CASE,
    )
    private val PAGO = Regex(
        "(pag(ó|o|aste|ado)|envi(aste|ó|o|ado)|compra|you (paid|sent)|payment)",
        RegexOption.IGNORE_CASE,
    )

    // RD$1,234.56 | US$5.30 | $5.30 USD | 5,30 USD | €4.00
    private val MONTO = Regex(
        "(?<pre>RD\\$|US\\$|DOP\\s?|USD\\s?|\\$|€)\\s?(?<num>\\d{1,3}(?:[.,]\\d{3})*(?:[.,]\\d{2})|\\d+(?:[.,]\\d{2})?)" +
            "(?:\\s?(?<suf>USD|DOP|EUR))?",
    )
    private val COMERCIO = Regex(
        "\\s(?:a|to)\\s+(?<nombre>[^\\n.!]+?)(?:\\s+(?:con|with|por|for|se\\s)|[.!]|$)",
        RegexOption.IGNORE_CASE,
    )

    fun parsear(texto: String): Pago? {
        val t = texto.replace(' ', ' ').trim()
        if (t.isEmpty() || RECIBIDO.containsMatchIn(t) || !PAGO.containsMatchIn(t)) return null
        val m = MONTO.find(t) ?: return null
        val pre = m.groups["pre"]?.value?.trim().orEmpty()
        val suf = m.groups["suf"]?.value.orEmpty()
        val moneda = when {
            suf == "DOP" || pre == "RD$" || pre == "DOP" -> "DOP"
            suf == "EUR" || pre == "€" -> return null  // no se maneja
            else -> "USD"
        }
        val centavos = numero(m.groups["num"]!!.value) ?: return null
        val resto = t.substring(m.range.last + 1)
        val comercio = COMERCIO.find(resto)?.groups?.get("nombre")?.value?.trim()?.trimEnd('.', ',')
            ?: return null
        return Pago(centavos, moneda, comercio)
    }

    /** "1,234.56", "1.234,56" o "5,30" -> centavos. */
    private fun numero(s: String): Long? {
        val decimalComa = Regex("[.,]\\d{2}$").find(s)?.value?.startsWith(",") == true
        val limpio = if (decimalComa) s.replace(".", "").replace(",", ".") else s.replace(",", "")
        return aCentavos(limpio)
    }
}
