package com.jeffersonbatista.finanzas.chat

/** Un trozo de texto con su estilo. */
data class Tramo(
    val texto: String,
    val negrita: Boolean = false,
    val cursiva: Boolean = false,
    val codigo: Boolean = false,
    val tachado: Boolean = false,
)

sealed interface Bloque {
    data class Titulo(val nivel: Int, val tramos: List<Tramo>) : Bloque
    data class Parrafo(val tramos: List<Tramo>) : Bloque
    data class Vineta(val sangria: Int, val tramos: List<Tramo>) : Bloque
    data class Numerada(val numero: String, val sangria: Int, val tramos: List<Tramo>) : Bloque
    data class Codigo(val texto: String) : Bloque
    /** Filas y celdas, sin la fila separadora (|---|). La primera es el encabezado. */
    data class Tabla(val filas: List<List<List<Tramo>>>) : Bloque
    data object Regla : Bloque
}

/**
 * Lo justo de Markdown para las respuestas de la IA: títulos, listas, código, tablas,
 * negritas, cursivas y tachado. Lo que no cierra bien se deja como texto, tal cual.
 */
object Markdown {
    private val TITULO = Regex("""^(#{1,6})\s+(.*?)\s*#*\s*$""")
    private val VINETA = Regex("""^(\s*)[-*+]\s+(.*)$""")
    private val NUMERADA = Regex("""^(\s*)(\d{1,3})[.)]\s+(.*)$""")
    private val REGLA = Regex("""^([-*_])(\s*\1){2,}$""")
    private val SEPARADOR = Regex("""^\|?\s*:?-{2,}:?\s*(\|\s*:?-{2,}:?\s*)*\|?$""")

    fun bloques(texto: String): List<Bloque> {
        val out = mutableListOf<Bloque>()
        val parrafo = mutableListOf<String>()
        val tabla = mutableListOf<List<List<Tramo>>>()
        fun cerrarParrafo() {
            if (parrafo.isNotEmpty()) out += Bloque.Parrafo(tramos(parrafo.joinToString(" ")))
            parrafo.clear()
        }
        fun cerrarTabla() {
            if (tabla.isNotEmpty()) out += Bloque.Tabla(tabla.toList())
            tabla.clear()
        }
        val lineas = texto.replace("\r\n", "\n").replace("\t", "    ").split('\n')
        var i = 0
        while (i < lineas.size) {
            val l = lineas[i]
            val t = l.trim()
            if (t.startsWith("```")) {
                cerrarParrafo(); cerrarTabla()
                val codigo = mutableListOf<String>()
                i++
                while (i < lineas.size && !lineas[i].trim().startsWith("```")) codigo += lineas[i++]
                out += Bloque.Codigo(codigo.joinToString("\n"))
                i++
                continue
            }
            if (t.startsWith("|")) {
                cerrarParrafo()
                if (!SEPARADOR.matches(t)) tabla += t.removePrefix("|").removeSuffix("|").split('|').map { tramos(it.trim()) }
                i++
                continue
            }
            cerrarTabla()
            val titulo = TITULO.matchEntire(t)
            val vineta = VINETA.matchEntire(l)
            val numerada = NUMERADA.matchEntire(l)
            when {
                t.isEmpty() -> cerrarParrafo()
                REGLA.matches(t) -> { cerrarParrafo(); out += Bloque.Regla }
                titulo != null -> { cerrarParrafo(); out += Bloque.Titulo(titulo.groupValues[1].length, tramos(titulo.groupValues[2])) }
                vineta != null -> { cerrarParrafo(); out += Bloque.Vineta(vineta.groupValues[1].length / 2, tramos(vineta.groupValues[2])) }
                numerada != null -> {
                    cerrarParrafo()
                    out += Bloque.Numerada(numerada.groupValues[2], numerada.groupValues[1].length / 2, tramos(numerada.groupValues[3]))
                }
                else -> parrafo += t
            }
            i++
        }
        cerrarParrafo(); cerrarTabla()
        return out
    }

    fun tramos(linea: String): List<Tramo> {
        val out = mutableListOf<Tramo>()
        analizar(linea, Tramo(""), out)
        // Junta los trozos seguidos con el mismo estilo
        return out.fold(mutableListOf()) { acc, t ->
            val ultimo = acc.lastOrNull()
            if (ultimo != null && ultimo.copy(texto = "") == t.copy(texto = "")) acc[acc.size - 1] = ultimo.copy(texto = ultimo.texto + t.texto)
            else acc += t
            acc
        }
    }

    private fun analizar(s: String, estilo: Tramo, out: MutableList<Tramo>) {
        val buf = StringBuilder()
        fun soltar() {
            if (buf.isNotEmpty()) out += estilo.copy(texto = buf.toString())
            buf.clear()
        }
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length && s[i + 1] in "*_`~#|\\") {
                buf.append(s[i + 1]); i += 2; continue
            }
            if (c == '`') {
                val fin = s.indexOf('`', i + 1)
                if (fin > i + 1) {
                    soltar()
                    out += estilo.copy(texto = s.substring(i + 1, fin), codigo = true)
                    i = fin + 1
                    continue
                }
            }
            val m = when {
                s.startsWith("**", i) -> "**"
                s.startsWith("__", i) -> "__"
                s.startsWith("~~", i) -> "~~"
                c == '*' -> "*"
                c == '_' -> "_"
                else -> null
            }
            if (m != null) {
                val fin = cierre(s, i, m)
                if (fin > 0) {
                    soltar()
                    val nuevo = when (m) {
                        "**", "__" -> estilo.copy(negrita = true)
                        "~~" -> estilo.copy(tachado = true)
                        else -> estilo.copy(cursiva = true)
                    }
                    analizar(s.substring(i + m.length, fin), nuevo, out)
                    i = fin + m.length
                    continue
                }
                // Sin cierre: el marcador entero queda como texto
                buf.append(m); i += m.length; continue
            }
            buf.append(c); i++
        }
        soltar()
    }

    /** Dónde cierra el marcador [m] abierto en [i], o -1 si no cierra (entonces es texto). */
    private fun cierre(s: String, i: Int, m: String): Int {
        val ini = i + m.length
        if (ini >= s.length || s[ini].isWhitespace()) return -1
        // pago_fijo: un guion bajo dentro de una palabra no es cursiva
        if (m[0] == '_' && i > 0 && s[i - 1].isLetterOrDigit()) return -1
        var j = s.indexOf(m, ini + 1)
        while (j > 0) {
            val antesOk = !s[j - 1].isWhitespace()
            val simpleOk = m.length == 2 || ((j + 1 >= s.length || s[j + 1] != m[0]) && s[j - 1] != m[0])
            val despuesOk = m[0] != '_' || j + m.length >= s.length || !s[j + m.length].isLetterOrDigit()
            if (antesOk && simpleOk && despuesOk) return j
            j = s.indexOf(m, j + 1)
        }
        return -1
    }
}
