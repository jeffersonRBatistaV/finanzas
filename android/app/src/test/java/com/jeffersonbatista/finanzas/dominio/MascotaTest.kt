package com.jeffersonbatista.finanzas.dominio

import com.jeffersonbatista.finanzas.data.local.AporteAhorro
import com.jeffersonbatista.finanzas.data.local.Categoria
import com.jeffersonbatista.finanzas.data.local.Meta
import com.jeffersonbatista.finanzas.data.local.Transaccion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MascotaTest {
    private fun d(s: String) = LocalDate.parse(s)

    // 15,000 por quincena, sin tarjeta; la meta reserva 1,000 por quincena
    private val config = mapOf("ingreso_quincena_15" to "15000", "ingreso_quincena_30" to "15000", "pago_tarjeta_mensual" to "0")
    private val metas = listOf(Meta("fondo", "Fondo", 10_000_000, 200_000))

    private fun gasto(monto: Long, fecha: String) =
        Transaccion(id = "g$fecha", tipo = "gasto", montoCentavos = monto, fecha = fecha, comercio = "Tienda", categoriaId = "otros", fuente = "popular")

    private fun foto(txs: List<Transaccion> = emptyList(), aportes: List<AporteAhorro> = emptyList()) =
        Foto(listOf(Categoria("otros", "Otros")), txs, emptyList(), aportes, metas, config)

    private fun calc(nacio: String, hoy: String, f: Foto = foto()) = Mascota.calcular(f, d(nacio), d(hoy), "Ceniza")

    @Test fun naceComoHuevoSinHistorial() {
        val m = calc("2026-12-07", "2026-12-07", foto(listOf(gasto(9_000_000, "2026-12-03"))))
        assertEquals(Mascota.HAMBRE_INICIAL, m.hambre)
        assertEquals(0, m.xp)
        assertEquals(Etapa.HUEVO, m.etapa)
        assertTrue(m.eventos.isEmpty())
    }

    @Test fun losDiasDentroDelLimiteLaAlimentanYEclosiona() {
        val m = calc("2026-11-30", "2026-12-03")
        assertEquals(3, m.eventos.count { it.tipo == TipoEvento.DIA_BIEN })
        assertEquals(70 + 3 * (Mascota.COMIDA_DIA - Mascota.DECAE), m.hambre)
        assertEquals(30, m.xp)
        assertEquals(Etapa.CRIA, m.etapa)
        assertTrue(m.eventos.any { it.tipo == TipoEvento.NIVEL && it.texto.contains("eclosionó") })
    }

    @Test fun pasarseLeDaHambreSinQuitarXp() {
        val m = calc("2026-11-30", "2026-12-03", foto(listOf(gasto(500_000, "2026-12-01"))))
        val tipos = m.eventos.filter { it.tipo != TipoEvento.NIVEL }.map { it.tipo }
        assertEquals(listOf(TipoEvento.DIA_BIEN, TipoEvento.DIA_MAL, TipoEvento.DIA_BIEN), tipos)
        assertEquals(70 + 7 - 18 + 7, m.hambre)
        assertEquals(20, m.xp)
    }

    @Test fun laBarraNoBajaDeCeroYLaXpNuncaBaja() {
        val gastos = (0L until 10L).map { gasto(2_000_000, d("2026-11-30").plusDays(it).toString()) }
        val m = calc("2026-11-30", "2026-12-10", foto(gastos))
        assertEquals(0, m.hambre)
        assertEquals(0, m.xp)
        assertEquals(Animo.TRISTE, m.animo)
        assertTrue(m.eventos.all { it.xp >= 0 })
    }

    @Test fun sieteDiasSeguidosDanBono() {
        val m = calc("2026-11-30", "2026-12-07")
        assertEquals(1, m.eventos.count { it.tipo == TipoEvento.RACHA })
        assertEquals(7 * Mascota.XP_DIA + Mascota.XP_RACHA, m.xp)
    }

    @Test fun cumplirElAhorroLaLlena() {
        val aporte = AporteAhorro("a1", "2026-12-02", 100_000, metaId = "fondo")
        val m = calc("2026-11-30", "2026-12-03", foto(listOf(gasto(500_000, "2026-11-30")), listOf(aporte)))
        assertEquals(TipoEvento.AHORRO, m.eventos.last { it.tipo != TipoEvento.NIVEL }.tipo)
        assertEquals(100, m.hambre)
        assertEquals(2 * Mascota.XP_DIA + Mascota.XP_AHORRO, m.xp)
    }

    @Test fun elAhorroDeAntesDeNacerNoCuenta() {
        val aporte = AporteAhorro("a1", "2026-11-30", 100_000, metaId = "fondo")
        val m = calc("2026-12-01", "2026-12-01", foto(aportes = listOf(aporte)))
        assertTrue(m.eventos.none { it.tipo == TipoEvento.AHORRO })
    }

    @Test fun quincenaSinAhorroLeDaHambre() {
        val m = calc("2026-11-15", "2026-11-30")
        val sin = m.eventos.single { it.tipo == TipoEvento.SIN_AHORRO }
        assertEquals(d("2026-11-30"), sin.fecha)
        assertEquals(-Mascota.CASTIGO_SIN_AHORRO, sin.hambre)
    }

    @Test fun etapasPorNivel() {
        assertEquals(1, Mascota.nivel(0))
        assertEquals(2, Mascota.nivel(25))
        assertEquals(Etapa.CRIA, Mascota.etapa(4))
        assertEquals(Etapa.JOVEN, Mascota.etapa(5))
        assertEquals(Etapa.ADULTO, Mascota.etapa(10))
        assertEquals(Mascota.xpPara(10), 2025)
    }

    @Test fun losCierresDelLimiteCoincidenConLosDiasDentro() {
        val f = foto(listOf(gasto(500_000, "2026-12-01")))
        val l = f.limite(d("2026-12-20"), Quincena.de(d("2026-12-07")))
        assertEquals(15, l.cierres.size)
        assertEquals(l.diasDentro, l.cierres.values.count { it })
    }
}
