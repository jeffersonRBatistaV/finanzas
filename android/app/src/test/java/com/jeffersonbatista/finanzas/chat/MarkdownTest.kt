package com.jeffersonbatista.finanzas.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownTest {
    private fun plano(s: String) = Tramo(s)

    @Test fun negritaYCursiva() {
        assertEquals(
            listOf(plano("Hoy puedes gastar "), Tramo("RD$8,141", negrita = true), plano(" y "), Tramo("nada más", cursiva = true)),
            Markdown.tramos("Hoy puedes gastar **RD$8,141** y *nada más*"),
        )
        assertEquals(
            listOf(Tramo("negrita con ", negrita = true), Tramo("cursiva", negrita = true, cursiva = true), Tramo(" adentro", negrita = true)),
            Markdown.tramos("**negrita con *cursiva* adentro**"),
        )
    }

    @Test fun loQueNoCierraQuedaComoTexto() {
        assertEquals(listOf(plano("5 * 3 = 15")), Markdown.tramos("5 * 3 = 15"))
        assertEquals(listOf(plano("*suelto")), Markdown.tramos("*suelto"))
        assertEquals(listOf(plano("usa pago_fijo y ahorro_auto")), Markdown.tramos("usa pago_fijo y ahorro_auto"))
    }

    @Test fun codigoYTachado() {
        assertEquals(
            listOf(Tramo("a*b*c", codigo = true), plano(" y "), Tramo("viejo", tachado = true)),
            Markdown.tramos("`a*b*c` y ~~viejo~~"),
        )
    }

    @Test fun titulosListasYParrafos() {
        val b = Markdown.bloques(
            """
            ### Resumen de la quincena
            Vas bien: gastaste
            menos que la anterior.

            - **Comida:** RD$2,300
              - Súper: RD$1,800
            * Transporte: RD$900
            1. Ahorra primero
            2) Luego paga la tarjeta
            ---
            """.trimIndent(),
        )
        assertEquals(Bloque.Titulo(3, listOf(plano("Resumen de la quincena"))), b[0])
        assertEquals(Bloque.Parrafo(listOf(plano("Vas bien: gastaste menos que la anterior."))), b[1])
        assertEquals(Bloque.Vineta(0, listOf(Tramo("Comida:", negrita = true), plano(" RD$2,300"))), b[2])
        assertEquals(Bloque.Vineta(1, listOf(plano("Súper: RD$1,800"))), b[3])
        assertEquals(Bloque.Vineta(0, listOf(plano("Transporte: RD$900"))), b[4])
        assertEquals(Bloque.Numerada("1", 0, listOf(plano("Ahorra primero"))), b[5])
        assertEquals(Bloque.Numerada("2", 0, listOf(plano("Luego paga la tarjeta"))), b[6])
        assertEquals(Bloque.Regla, b[7])
        assertEquals(8, b.size)
    }

    @Test fun bloqueDeCodigoNoSeInterpreta() {
        val b = Markdown.bloques("Mira:\n```\n**no** - es lista\n```\nfin")
        assertEquals(Bloque.Codigo("**no** - es lista"), b[1])
        assertEquals(Bloque.Parrafo(listOf(plano("fin"))), b[2])
    }

    @Test fun tablaSinSeparador() {
        val b = Markdown.bloques("| Categoría | Gastado |\n|---|---:|\n| **Comida** | RD$2,300 |\n| Otros | RD$400 |")
        val t = b.single() as Bloque.Tabla
        assertEquals(3, t.filas.size)
        assertEquals(listOf(plano("Categoría")), t.filas[0][0])
        assertEquals(listOf(Tramo("Comida", negrita = true)), t.filas[1][0])
        assertEquals(listOf(plano("RD$400")), t.filas[2][1])
    }

    @Test fun respuestaTipicaDeLaIa() {
        val b = Markdown.bloques(
            "¡Claro! Esto es lo que llevas:\n\n**Hoy puedes gastar:** RD$8,141\n\n### Consejos\n1. **No pidas delivery** esta semana.\n2. Revisa *Netflix*.",
        )
        assertEquals(5, b.size)
        assertTrue(b[1] is Bloque.Parrafo)
        assertTrue(b.none { bl -> bl is Bloque.Parrafo && bl.tramos.any { it.texto.contains("**") || it.texto.contains("###") } })
    }
}
