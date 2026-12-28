package com.jeffersonbatista.finanzas.dominio

import com.jeffersonbatista.finanzas.data.local.Transaccion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SugerenciasTest {
    private fun t(id: String, comercio: String, fecha: String, cat: String? = "comida", tipo: String = "gasto") =
        Transaccion(id = id, tipo = tipo, montoCentavos = 100, fecha = fecha, comercio = comercio, categoriaId = cat, fuente = "popular")

    private val txs = listOf(
        t("1", "SHELL", "2026-12-01", "combustible"), t("2", "SHELL", "2026-12-05", "combustible"),
        t("3", "Bravo", "2026-12-09"), t("4", "PIZZA HUT", "2026-12-10"), t("5", "Trabajo", "2026-12-11", null, "ingreso"),
    )

    @Test fun primeroLosMasUsadosYSinIngresos() {
        assertEquals(listOf("Shell", "Pizza Hut", "Bravo"), Sugerencias.comercios(txs).map { it.nombre })
        assertEquals("combustible", Sugerencias.comercios(txs).first().categoriaId)
    }

    @Test fun loNuncaClasificadoNoTraeCategoria() {
        assertEquals(null, Sugerencias.comercios(listOf(t("9", "Nuevo", "2026-12-12", CATEGORIA_POR_DEFECTO))).single().categoriaId)
    }

    @Test fun filtraPorLoEscrito() {
        val l = Sugerencias.comercios(txs)
        assertEquals(listOf("Pizza Hut"), Sugerencias.para(l, "piz").map { it.nombre })
        assertEquals(listOf("Pizza Hut"), Sugerencias.para(l, "hut").map { it.nombre })
        assertTrue(Sugerencias.para(l, "shell").isEmpty())
        assertEquals(2, Sugerencias.para(l, "", 2).size)
    }

    @Test fun nombresSinGritar() {
        assertEquals("Shell Av. Luperon", nombreComercio("SHELL AV. LUPERON"))
        assertEquals("McDonald's", nombreComercio("McDonald's"))
        assertEquals("KFC", nombreComercio("KFC"))
        assertEquals("Paypal *Steam", nombreComercio("PAYPAL *STEAM"))
    }
}
