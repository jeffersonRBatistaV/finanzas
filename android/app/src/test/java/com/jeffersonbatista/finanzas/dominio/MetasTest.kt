package com.jeffersonbatista.finanzas.dominio

import com.jeffersonbatista.finanzas.data.local.AporteAhorro
import com.jeffersonbatista.finanzas.data.local.Meta
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class MetasTest {
    private val hoy = LocalDate.parse("2026-12-08")

    @Test
    fun cadaMetaSumaSusAportes() {
        val metas = listOf(
            Meta("emergencia", "Fondo de emergencia", 20_000_00, 2_750_00, 0),
            Meta("viaje", "Viaje", 50_000_00, 5_000_00, 1),
        )
        val aportes = listOf(
            AporteAhorro("a", "2026-11-15", 2_750_00),
            AporteAhorro("b", "2026-11-15", 10_000_00, metaId = "viaje"),
            AporteAhorro("c", "2026-12-01", 1_000_00, metaId = "viaje", borrado = true),
        )
        val r = Calculos.metas(metas, aportes, Presupuesto(), hoy)
        assertEquals(listOf("emergencia", "viaje"), r.map { it.meta.id })
        assertEquals(2_750_00L, r[0].ahorrado)
        assertEquals(10_000_00L, r[1].ahorrado)
        assertEquals(8, r[1].mesesRestantes)
        assertEquals(20.0, r[1].porcentaje, 0.01)
    }

    @Test
    fun sinMetasSincronizadasMuestraElFondo() {
        val r = Calculos.metas(emptyList(), emptyList(), Presupuesto(metaAhorro = 1_000_00), hoy)
        assertEquals("Fondo de emergencia", r.single().meta.nombre)
        assertEquals(1_000_00L, r.single().meta.metaCentavos)
    }

    @Test
    fun metaAlcanzada() {
        val r = Calculos.metas(
            listOf(Meta("x", "X", 1_000_00, 500_00)), listOf(AporteAhorro("a", "2026-12-01", 1_500_00, metaId = "x")),
            Presupuesto(), hoy,
        )
        assertEquals(0, r.single().mesesRestantes)
        assertEquals(100.0, r.single().porcentaje, 0.01)
    }
}
