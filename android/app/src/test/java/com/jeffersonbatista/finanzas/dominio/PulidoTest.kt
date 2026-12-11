package com.jeffersonbatista.finanzas.dominio

import com.jeffersonbatista.finanzas.data.local.Transaccion
import com.jeffersonbatista.finanzas.notif.Recordatorios
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class PulidoTest {
    private fun tx(id: String, monto: Long, fecha: String, tipo: String = "gasto", cat: String? = "otros", manual: Boolean = false) =
        Transaccion(id = id, tipo = tipo, montoCentavos = monto, fecha = fecha, categoriaId = cat, categoriaManual = manual)

    @Test fun agrupaPorDiaSinSumarIngresos() {
        val dias = Analisis.porDias(
            listOf(
                tx("a", 10_000, "2026-12-09"), tx("b", 4_000, "2026-12-09", "reembolso"),
                tx("c", 90_000, "2026-12-09", "ingreso"), tx("d", 5_000, "2026-12-08"),
            ),
            62.0,
        )
        assertEquals(listOf(LocalDate.parse("2026-12-09"), LocalDate.parse("2026-12-08")), dias.map { it.fecha })
        assertEquals(listOf(6_000L, 5_000L), dias.map { it.total })
        assertEquals(3, dias.first().movimientos.size)
    }

    @Test fun porClasificarSoloGastosSinRevisar() {
        assertTrue(Calculos.porClasificar(tx("a", 1, "2026-12-09")))
        assertFalse(Calculos.porClasificar(tx("a", 1, "2026-12-09", manual = true)))
        assertFalse(Calculos.porClasificar(tx("a", 1, "2026-12-09", cat = "comida")))
        assertFalse(Calculos.porClasificar(tx("a", 1, "2026-12-09", tipo = "ingreso")))
    }

    @Test fun efectoDeAnotarUnGasto() {
        val l = EstadoLimite(true, 100_000, 30_000, 900_000, 5, 100_000, 0, 0)
        assertEquals("Hoy te quedarán RD$500.", Limite.efecto(l, 20_000))
        assertEquals("Te pasarás por RD$300 del límite de hoy.", Limite.efecto(l, 100_000))
    }

    @Test fun plurales() {
        assertEquals("1 gasto", plural(1, "gasto", "gastos"))
        assertEquals("0 gastos", plural(0, "gasto", "gastos"))
    }

    @Test fun elWidgetCambiaDespuesDeMedianoche() {
        val m = LocalDateTime.parse("2027-01-01T00:05")
        assertEquals(m, Recordatorios.proximaMedianoche(LocalDateTime.parse("2026-12-31T23:59")))
        assertEquals(m, Recordatorios.proximaMedianoche(LocalDateTime.parse("2026-12-31T00:05")))
    }
}
