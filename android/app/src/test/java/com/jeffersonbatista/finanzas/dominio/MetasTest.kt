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

class DivisionTest {
    private fun tx(partes: String, monto: Long = 3_000_00) =
        com.jeffersonbatista.finanzas.data.local.Transaccion(
            "t", "gasto", monto, fecha = "2026-12-03", comercio = "SIRENA", categoriaId = "comida", partes = partes,
        )

    @Test
    fun repartePorCategoria() {
        val partes = Calculos.escribirPartes(listOf(com.jeffersonbatista.finanzas.data.local.Parte("compras", 1_000_00)))
        val t = tx(partes)
        assertEquals(listOf("comida" to 2_000_00L, "compras" to 1_000_00L), Calculos.repartir(t))
        val g = Calculos.gastoPorCategoria(listOf(t), Quincena.de(LocalDate.parse("2026-12-03")), 60.0)
        assertEquals(2_000_00L, g["comida"])
        assertEquals(1_000_00L, g["compras"])
    }

    @Test
    fun partesInvalidasVanALaPrincipal() {
        assertEquals(listOf("comida" to 100L), Calculos.repartir(tx("{malo", 100)))
        val demasiado = Calculos.escribirPartes(listOf(com.jeffersonbatista.finanzas.data.local.Parte("compras", 500)))
        assertEquals(listOf("comida" to 100L), Calculos.repartir(tx(demasiado, 100)))
        assertEquals("", Calculos.escribirPartes(emptyList()))
    }
}

class AvisoRecordatoriosTest {
    @Test
    fun avisaDeHoyYMananaUnaVezPorTitulo() {
        val r = com.jeffersonbatista.finanzas.notif.Recordatorios.paraAviso(LocalDate.parse("2026-12-03"))
        // El 4 toca internet (mañana de mañana y tarde cuentan como uno)
        assertEquals(listOf("Pagar internet"), r.map { it.second.titulo })
        assertEquals(LocalDate.parse("2026-12-04"), r.single().first)
        assertEquals(emptyList<String>(), com.jeffersonbatista.finanzas.notif.Recordatorios.paraAviso(LocalDate.parse("2026-12-08")).map { it.second.titulo })
    }
}
