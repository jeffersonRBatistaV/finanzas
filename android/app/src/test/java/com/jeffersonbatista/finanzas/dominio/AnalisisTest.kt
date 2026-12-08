package com.jeffersonbatista.finanzas.dominio

import com.jeffersonbatista.finanzas.data.local.Categoria
import com.jeffersonbatista.finanzas.data.local.Transaccion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AnalisisTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun g(id: String, monto: Long, fecha: String, comercio: String, cat: String = "otros") =
        Transaccion(id = id, tipo = "gasto", montoCentavos = monto, fecha = fecha, comercio = comercio, categoriaId = cat)

    @Test fun ritmoDeLaQuincena() {
        val q = Quincena.de(d("2026-12-07")) // 30 nov – 14 dic: 15 días
        val r = Analisis.ritmo(q, d("2026-12-04"), gastado = 500_000, gastable = 1_500_000)
        assertEquals(15, r.diasTotales)
        assertEquals(5, r.diasTranscurridos)
        assertEquals(11, r.diasRestantes)
        assertEquals(1_000_000L / 11, r.porDia)
        assertEquals(1_500_000L, r.proyeccion) // 5,000 en 5 días -> 15,000 en 15
        assertEquals(500_000L, r.ideal)
    }

    @Test fun ritmoSinDisponibleNoEsNegativo() {
        val q = Quincena.de(d("2026-12-07"))
        val r = Analisis.ritmo(q, d("2026-12-10"), gastado = 2_000_000, gastable = 1_000_000)
        assertEquals(0L, r.porDia)
    }

    @Test fun historialDeQuincenas() {
        val txs = listOf(g("1", 10_000, "2026-12-01", "A"), g("2", 20_000, "2026-11-20", "B"), g("3", 5_000, "2026-10-01", "C"))
        val h = Analisis.historial(txs, Quincena.de(d("2026-12-07")), Presupuesto(ingreso30 = 100), n = 3)
        assertEquals(3, h.size)
        assertEquals(d("2026-11-30"), h.last().quincena.inicio)
        assertEquals(10_000L, h.last().gastado)
        assertEquals(20_000L, h[1].gastado)
        assertEquals(100L, h.last().ingreso)
    }

    @Test fun detectaSuscripcionMensual() {
        val txs = listOf(
            g("1", 59_900, "2026-09-05", "NETFLIX.COM"),
            g("2", 59_900, "2026-10-05", "NETFLIX.COM"),
            g("3", 61_000, "2026-11-05", "NETFLIX.COM"),
            g("4", 300_000, "2026-11-06", "SUPERMERCADO NACIONAL"),
            g("5", 80_000, "2026-11-20", "SUPERMERCADO NACIONAL"),
        )
        val r = Analisis.recurrentes(txs, 62.0, d("2026-12-01"))
        assertEquals(1, r.size)
        assertEquals("NETFLIX.COM", r[0].comercio)
        assertEquals(d("2026-12-05"), r[0].proxima)
        assertEquals(3, r[0].veces)
    }

    @Test fun recurrenteAbandonadoNoAparece() {
        val txs = listOf(g("1", 50_000, "2026-05-05", "SPOTIFY"), g("2", 50_000, "2026-06-05", "SPOTIFY"))
        assertTrue(Analisis.recurrentes(txs, 62.0, d("2026-12-01")).isEmpty())
    }

    @Test fun comparaConQuincenaAnterior() {
        val cats = listOf(Categoria("comida", "Comida"), Categoria("otros", "Otros"))
        val txs = listOf(g("1", 30_000, "2026-12-01", "X", "comida"), g("2", 10_000, "2026-11-20", "X", "comida"))
        val c = Analisis.comparacion(cats, txs, Quincena.de(d("2026-12-07")), 62.0)
        assertEquals(1, c.size)
        assertEquals(20_000L, c[0].diferencia)
    }

    @Test fun topComerciosAgrupaPorNombre() {
        val txs = listOf(g("1", 100, "2026-12-01", "Uber Eats"), g("2", 200, "2026-12-02", "UBER EATS"), g("3", 50, "2026-12-02", "Shell"))
        val top = Analisis.topComercios(txs, Quincena.de(d("2026-12-07")), 62.0)
        assertEquals(300L, top[0].total)
        assertEquals(2, top[0].veces)
    }
}

class ExportarTest {
    @Test fun csvEscapaYUsaNombres() {
        val cats = listOf(Categoria("comida", "Comida"))
        val txs = listOf(
            Transaccion(id = "1", tipo = "gasto", montoCentavos = 123456, fecha = "2026-12-01", comercio = "Pizza, \"La\"", categoriaId = "comida"),
            Transaccion(id = "2", tipo = "gasto", montoCentavos = 100, fecha = "2026-12-02", comercio = "X", borrado = true),
        )
        val csv = com.jeffersonbatista.finanzas.data.Exportar.csv(txs, cats)
        val lineas = csv.trimEnd().split("\r\n")
        assertEquals(2, lineas.size)
        assertEquals("2026-12-01,Gasto,\"Pizza, \"\"La\"\"\",Comida,1234.56,DOP,manual,,", lineas[1])
    }

    @Test fun privacidadOcultaMontos() {
        Privacidad.oculto = true
        try {
            assertEquals("RD$•••", pesos(5000))
        } finally {
            Privacidad.oculto = false
        }
        assertEquals("RD$50.00", pesos(5000))
    }
}

class ResumenesYSubidasTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun g(id: String, monto: Long, fecha: String, comercio: String, cat: String = "otros") =
        Transaccion(id = id, tipo = "gasto", montoCentavos = monto, fecha = fecha, comercio = comercio, categoriaId = cat)

    @Test fun detectaSubidaDePrecio() {
        val txs = listOf(
            g("1", 50_000, "2026-09-05", "SPOTIFY"),
            g("2", 50_000, "2026-10-05", "SPOTIFY"),
            g("3", 56_000, "2026-11-05", "SPOTIFY"),
        )
        val r = Analisis.recurrentes(txs, 62.0, d("2026-11-20"))
        assertEquals(1, r.size)
        assertEquals(50_000L, r[0].montoTipico)
        assertEquals(56_000L, r[0].subioA)
    }

    @Test fun textoDeCierreDeQuincena() {
        val q = Quincena.de(d("2026-12-07"))
        val txs = listOf(g("1", 1_000_000, "2026-12-01", "X", "comida"), g("2", 500_000, "2026-11-20", "Y", "comida"))
        val (titulo, texto) = com.jeffersonbatista.finanzas.notif.Resumenes.textoCierre(
            q, txs, mapOf("comida" to "Comida"), Presupuesto(ingreso30 = 2_000_000, apartado30 = 500_000),
        )
        assertEquals("Quincena cerrada: te sobraron RD$5,000", titulo)
        assertTrue(texto, texto.startsWith("Gastaste RD$10,000 de RD$15,000 (66%)."))
        assertTrue(texto, texto.contains("RD$5,000 más que la anterior"))
        assertTrue(texto, texto.contains("Donde más: Comida"))
    }

    @Test fun textoDeLaSemana() {
        val txs = listOf(g("1", 30_000, "2026-12-06", "A", "comida"), g("2", 10_000, "2026-11-20", "B", "comida"))
        val (titulo, _) = com.jeffersonbatista.finanzas.notif.Resumenes.textoSemana(d("2026-12-06"), txs, emptyMap(), Presupuesto())
        assertEquals("Tu semana: RD$300 en 1 gasto(s)", titulo)
    }
}

class IngresosExtraTest {
    @Test fun ingresoExtraSumaAlDisponibleYNoAlGasto() {
        val q = Quincena.de(LocalDate.parse("2026-12-07"))
        val txs = listOf(
            Transaccion(id = "1", tipo = "ingreso", montoCentavos = 1_100_000, fecha = "2026-11-30", comercio = "Depósito"),
            Transaccion(id = "2", tipo = "gasto", montoCentavos = 100_000, fecha = "2026-12-01", comercio = "X", categoriaId = "otros"),
            Transaccion(id = "3", tipo = "ingreso", montoCentavos = 500_000, fecha = "2026-11-20", comercio = "Fuera"),
        )
        val r = Calculos.resumen(
            LocalDate.parse("2026-12-07"), listOf(Categoria("otros", "Otros")), txs, emptyList(), emptyList(),
            Presupuesto(ingreso30 = 2_000_000, apartado30 = 0),
        )
        assertEquals(1_100_000L, r.ingresosExtra)
        assertEquals(100_000L, r.gastado)
        assertEquals(2_000_000L + 1_100_000 - 100_000, r.disponible)
        assertEquals(1, q.diaCobro / 30)
    }
}
