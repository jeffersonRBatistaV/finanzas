package com.jeffersonbatista.finanzas.dominio

import com.jeffersonbatista.finanzas.data.local.Categoria
import com.jeffersonbatista.finanzas.data.local.CorteTarjeta
import com.jeffersonbatista.finanzas.data.local.Meta
import com.jeffersonbatista.finanzas.data.local.Transaccion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SalirTarjetaTest {
    @Test fun sinInteresesEsUnaDivision() {
        assertEquals(PlanTarjeta(10, 0), SalirTarjeta.plan(1_000_000, 100_000, 0.0))
        assertEquals(PlanTarjeta(11, 0), SalirTarjeta.plan(1_000_001, 100_000, 0.0))
        assertEquals(PlanTarjeta(0, 0), SalirTarjeta.plan(0, 100_000, 60.0))
    }

    @Test fun conInteresesTardaMas() {
        // 10,000 al 5 % mensual pagando 1,000: más de 10 meses
        val plan = SalirTarjeta.plan(1_000_000, 100_000, 60.0)!!
        assertEquals(15, plan.meses)
        assertTrue(plan.intereses > 400_000)
    }

    @Test fun siNoCubreLosInteresesNoTermina() {
        assertNull(SalirTarjeta.plan(1_000_000, 50_000, 60.0))
        assertNull(SalirTarjeta.plan(1_000_000, 0, 0.0))
    }
}

class CierreTest {
    // La quincena del 15 al 29 de noviembre
    private val hoy = LocalDate.parse("2026-12-01")
    private val config = mapOf("ingreso_quincena_15" to "20000", "ingreso_quincena_30" to "20000", "pago_tarjeta_mensual" to "0")
    private val metas = listOf(Meta("fondo", "Fondo", 10_000_000, 0))

    private fun gasto(monto: Long, fecha: String = "2026-11-20", tipo: String = "gasto", id: String = "g$fecha$tipo") =
        Transaccion(id = id, tipo = tipo, montoCentavos = monto, fecha = fecha, categoriaId = "otros")

    private fun foto(txs: List<Transaccion>, cortes: List<CorteTarjeta> = emptyList(), cfg: Map<String, String> = config) =
        Foto(listOf(Categoria("otros", "Otros")), txs, cortes, emptyList(), metas, cfg)

    @Test fun sinDeudaElSobranteVaALasMetas() {
        val c = Cierres.pendiente(foto(listOf(gasto(1_500_000))), hoy)!!
        assertEquals(500_000L, c.sobrante)
        assertEquals(0L, c.aTarjeta)
        assertEquals("fondo" to 500_000L, c.aMeta)
        assertEquals(15, c.diasTotales)
        assertEquals(14, c.diasDentro)
    }

    @Test fun pasarseNoPideMoverNada() {
        val c = Cierres.pendiente(foto(listOf(gasto(2_500_000))), hoy)!!
        assertEquals(-500_000L, c.sobrante)
        assertFalse(c.pideMover)
    }

    @Test fun soloSaleUnaVezYLosPrimerosDias() {
        val txs = listOf(gasto(1_500_000))
        assertNotNull(Cierres.pendiente(foto(txs), LocalDate.parse("2026-12-06")))
        assertNull(Cierres.pendiente(foto(txs), LocalDate.parse("2026-12-07")))
        val respuesta = Compromisos.escribirRespuesta(RespuestaCompromiso(razon = Cierres.CERRADO))
        assertNull(Cierres.pendiente(foto(txs, cfg = config + ("compromiso:cierre-2026-11-15" to respuesta)), hoy))
        assertNull(Cierres.pendiente(foto(emptyList()), hoy))
        assertNull(Cierres.pendiente(foto(txs, cfg = emptyMap()), hoy))
    }

    @Test fun elPagoDelCierreNoCuentaComoElDeLaQuincena() {
        val cfg = config + ("pago_tarjeta_mensual" to "3000")
        val dia = LocalDate.parse("2026-12-16")
        val pago = gasto(200_000, "2026-12-16", "pago_tarjeta", "cierre-2026-11-30")
        assertEquals(300_000L, foto(listOf(pago), cfg = cfg).compromisos(dia).first { it.tipo == TipoCompromiso.TARJETA }.falta)
    }

    @Test fun primeroLaTarjeta() {
        val corte = CorteTarjeta(id = "c", balanceCentavos = 300_000, fechaLimite = "2026-12-24")
        val c = Cierres.pendiente(foto(listOf(gasto(1_500_000)), listOf(corte)), hoy)!!
        assertEquals(300_000L, c.aTarjeta)
        assertEquals("fondo" to 200_000L, c.aMeta)
    }
}
