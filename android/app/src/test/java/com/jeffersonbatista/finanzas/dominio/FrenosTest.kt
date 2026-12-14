package com.jeffersonbatista.finanzas.dominio

import com.jeffersonbatista.finanzas.data.local.AporteAhorro
import com.jeffersonbatista.finanzas.data.local.Categoria
import com.jeffersonbatista.finanzas.data.local.CorteTarjeta
import com.jeffersonbatista.finanzas.data.local.Meta
import com.jeffersonbatista.finanzas.data.local.Transaccion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

private fun d(s: String): LocalDate = LocalDate.parse(s)

private fun gasto(id: String, monto: Long, fecha: String, comercio: String = "X", cat: String = "otros", fuente: String = "popular") =
    Transaccion(id = id, tipo = "gasto", montoCentavos = monto, fecha = fecha, comercio = comercio, categoriaId = cat, fuente = fuente)

class LimiteTest {
    private val q = Quincena.de(d("2026-12-07")) // 30 nov – 14 dic: 15 días

    private fun calc(hoy: String, gastos: Map<LocalDate, Long> = emptyMap(), entradas: Map<LocalDate, Long> = emptyMap(), comprometido: Long = 0) =
        Limite.calcular(q, d(hoy), 1_500_000, comprometido, entradas, gastos)

    @Test fun reparteLoQueQuedaEntreLosDias() {
        val l = calc("2026-11-30", comprometido = 300_000)
        assertEquals(80_000L, l.limiteHoy)
        assertEquals(15, l.diasRestantes)
        assertEquals(1_200_000L, l.libre)
    }

    @Test fun noGastarNoSubeElLimiteSinoLaAlcancia() {
        val l = calc("2026-12-02")
        assertEquals(100_000L, l.limiteHoy)
        assertEquals(200_000L, l.alcancia)
        assertEquals(2, l.racha)
    }

    @Test fun pasarseBajaLosDiasSiguientes() {
        val l = calc("2026-12-01", gastos = mapOf(d("2026-11-30") to 500_000L))
        assertEquals(1_000_000L / 14, l.limiteHoy)
        assertEquals(0, l.racha)
        val hoy = calc("2026-11-30", gastos = mapOf(d("2026-11-30") to 500_000L))
        assertTrue(hoy.pasado)
        assertEquals(-400_000L, hoy.quedaHoy)
        assertEquals(1_000_000L / 14, hoy.limiteManana)
    }

    @Test fun elDineroQueEntraSubeElLimite() {
        val l = calc("2026-12-01", entradas = mapOf(d("2026-12-01") to 140_000L))
        assertEquals(110_000L, l.limiteHoy)
    }

    @Test fun sinDineroElLimiteEsCero() {
        val l = calc("2026-12-01", comprometido = 2_000_000)
        assertEquals(0L, l.limiteHoy)
        assertTrue(l.libre < 0)
        assertFalse(l.pasado)
        assertFalse(Limite.calcular(q, d("2026-12-01"), 0, 0, emptyMap(), emptyMap()).activo)
    }

    @Test fun ultimoDiaDeLaQuincena() {
        val l = calc("2026-12-14")
        assertEquals(1, l.diasRestantes)
        assertEquals(0L, l.limiteManana)
        assertEquals(1_400_000L, l.alcancia)
    }
}

class CompromisosTest {
    private val config = mapOf("ingreso_quincena_15" to "20000", "ingreso_quincena_30" to "20000", "pago_tarjeta_mensual" to "3000")
    private val metas = listOf(Meta("emergencia", "Fondo", 2_000_000, 200_000))
    private val hoy = d("2026-12-05")

    private fun foto(
        txs: List<Transaccion> = emptyList(), aportes: List<AporteAhorro> = emptyList(),
        cortes: List<CorteTarjeta> = emptyList(), cfg: Map<String, String> = config,
    ) = Foto(listOf(Categoria("otros", "Otros")), txs, cortes, aportes, metas, cfg)

    @Test fun apartaAhorroYPagosDeLaQuincena() {
        val f = foto()
        assertEquals(mapOf(TipoCompromiso.AHORRO to 100_000L, TipoCompromiso.PAGO_FIJO to 150_000L), f.compromisos(hoy).associate { it.tipo to it.monto })
        assertEquals(1_750_000L, f.resumen(hoy).disponible)
        assertEquals(1_750_000L, f.limite(hoy).libre)
        // La tarjeta (día 24) cae en la del 15 y el internet no
        assertEquals(
            mapOf(TipoCompromiso.AHORRO to 100_000L, TipoCompromiso.TARJETA to 300_000L),
            f.compromisos(d("2026-12-16")).associate { it.tipo to it.monto },
        )
    }

    @Test fun unPagoFijoCobradoPorElBancoNoSeRestaDosVeces() {
        val f = foto(listOf(gasto("b", 150_000, "2026-12-05", "PAGO INTERNET HOGAR")))
        val c = f.compromisos(hoy).first { it.tipo == TipoCompromiso.PAGO_FIJO }
        assertTrue(c.hecho)
        assertEquals("b", c.gastoId)
        assertEquals(1_750_000L, f.resumen(hoy).disponible)
        assertEquals(1_750_000L, f.limite(hoy).libre)
        assertEquals("ya estaba reservado: no gasta el límite de hoy", 0L, f.limite(hoy).gastadoHoy)
    }

    @Test fun elAhorroConfirmadoSigueApartado() {
        val f = foto(aportes = listOf(AporteAhorro("ahorro-2026-11-30-emergencia", "2026-12-01", 100_000)))
        val c = f.compromisos(hoy).first { it.tipo == TipoCompromiso.AHORRO }
        assertTrue(c.hecho)
        assertEquals(1_750_000L, f.limite(hoy).libre)
    }

    @Test fun elAporteAutomaticoViejoCubreElMes() {
        val f = foto(aportes = listOf(AporteAhorro("auto-2026-11", "2026-11-15", 200_000)))
        assertTrue(f.compromisos(hoy).none { it.tipo == TipoCompromiso.AHORRO })
    }

    @Test fun laTarjetaNoPideMasDeLoQueDebes() {
        val f = foto(cortes = listOf(CorteTarjeta("c", 50_000, "2026-12-24")))
        assertEquals(50_000L, f.compromisos(d("2026-12-16")).first { it.tipo == TipoCompromiso.TARJETA }.falta)
        val pagada = foto(
            listOf(Transaccion(id = "p", tipo = "pago_tarjeta", montoCentavos = 50_000, fecha = "2026-12-16")),
            cortes = listOf(CorteTarjeta("c", 50_000, "2026-12-24")),
        )
        assertTrue(pagada.compromisos(d("2026-12-17")).first { it.tipo == TipoCompromiso.TARJETA }.hecho)
    }

    @Test fun sinIngresosNoHayCompromisos() {
        assertTrue(foto(cfg = emptyMap()).compromisos(hoy).isEmpty())
    }

    @Test fun diasEnMesesCortos() {
        val feb = Quincena.de(d("2027-02-28"))
        assertEquals(d("2027-02-28"), Compromisos.fechaEn(feb, 31))
        assertEquals(d("2027-03-04"), Compromisos.fechaEn(feb, 4))
        assertNull(Compromisos.fechaEn(feb, 20))
        assertEquals(d("2026-12-31"), Compromisos.fechaEn(Quincena.de(d("2027-01-02")), 31))
    }

    @Test fun preguntaHastaQueRespondas() {
        fun pregunta(dia: String, extra: Map<String, String> = emptyMap()) = foto().let {
            Compromisos.preguntas(it.compromisos(d(dia)), emptyList(), extra, d(dia)).map { c -> c.tipo }
        }
        assertEquals(listOf(TipoCompromiso.AHORRO), pregunta("2026-12-02"))
        assertEquals(listOf(TipoCompromiso.AHORRO, TipoCompromiso.PAGO_FIJO), pregunta("2026-12-04"))
        // "Todavía no": el pago espera a mañana, pero posponer no calla el ahorro
        val resp = Compromisos.escribirRespuesta(RespuestaCompromiso(pospuesto = 1, preguntado = "2026-12-04"))
        val cfg = mapOf("compromiso:ahorro-2026-11-30" to resp, "compromiso:pago-internet-2026-12" to resp)
        assertEquals(listOf(TipoCompromiso.AHORRO), pregunta("2026-12-04", cfg))
        assertEquals(listOf(TipoCompromiso.AHORRO, TipoCompromiso.PAGO_FIJO), pregunta("2026-12-05", cfg))
        val razon = Compromisos.escribirRespuesta(RespuestaCompromiso(razon = "Se dañó el carro"))
        assertEquals(listOf(TipoCompromiso.PAGO_FIJO), pregunta("2026-12-05", mapOf("compromiso:ahorro-2026-11-30" to razon)))
    }

    @Test fun elPagoAtrasadoSeSiguePreguntando() {
        val f = foto()
        val dia = d("2026-12-15")
        val dentro = d("2026-12-14")
        assertTrue(Compromisos.preguntas(emptyList(), f.compromisos(dia, Quincena.de(dia).anterior()), emptyMap(), dentro).any { it.tipo == TipoCompromiso.PAGO_FIJO })
        assertTrue(Compromisos.preguntas(emptyList(), f.compromisos(dia, Quincena.de(dia).anterior()), emptyMap(), dia).isEmpty()) // más de 10 días
    }

    @Test fun elCorreoTardioReemplazaAlConfirmado() {
        val pagos = PagosFijos.desde(emptyMap())
        val manual = gasto("pago-internet-2026-12", 150_000, "2026-12-04", "Internet", fuente = "manual")
        assertEquals(listOf(manual), Compromisos.confirmadosQueSobran(listOf(manual, gasto("b", 150_000, "2026-12-08", "INTERNET CLARO")), pagos))
        assertTrue(Compromisos.confirmadosQueSobran(listOf(manual, gasto("b", 150_000, "2026-12-12", "INTERNET CLARO")), pagos).isEmpty())
        assertTrue(Compromisos.confirmadosQueSobran(listOf(manual, gasto("b", 150_000, "2026-12-05", "SHELL NACO")), pagos).isEmpty())
    }

    @Test fun pagosFijosSeEditanYSeQuitan() {
        assertEquals(listOf("Internet"), PagosFijos.desde(emptyMap()).map { it.nombre })
        val quitado = PagosFijos.escribir(PagoFijo("internet", "Internet", 150_000, 4, activo = false))
        val renta = PagosFijos.escribir(PagoFijo("r", "Alquiler", 800_000, 1))
        assertEquals(listOf("Alquiler"), PagosFijos.desde(mapOf("pago_fijo:internet" to quitado, "pago_fijo:r" to renta, "pago_fijo:x" to "{roto")).map { it.nombre })
    }
}

class AlertasInicioTest {
    private val hoy = d("2026-12-07")
    private val cats = listOf(Categoria("combustible", "Combustible", 475_000), Categoria("otros", "Otros"))

    private fun detectar(txs: List<Transaccion>, cortes: List<CorteTarjeta> = emptyList(), cfg: Map<String, String> = emptyMap(), sync: Long? = null) =
        AlertasInicio.detectar(Foto(cats, txs, cortes, emptyList(), emptyList(), cfg), hoy, 100L * 3_600_000, sync)

    @Test fun nadaQueAvisar() {
        assertTrue(detectar(listOf(gasto("1", 100_000, "2026-12-06", cat = "combustible"))).isEmpty())
    }

    @Test fun topes() {
        val pasado = detectar(listOf(gasto("1", 500_000, "2026-12-06", "SHELL", "combustible"))).single()
        assertEquals("Pasaste el tope de Combustible", pasado.titulo)
        val cerca = detectar(listOf(gasto("1", 400_000, "2026-12-06", "SHELL", "combustible"))).single()
        assertEquals("Combustible está cerca del tope", cerca.titulo)
        // Si vuelve a gastar, la clave cambia y vuelve a salir
        val mas = detectar(listOf(gasto("1", 500_000, "2026-12-06", "SHELL", "combustible"), gasto("2", 10_000, "2026-12-07", "ESSO", "combustible")))
        assertFalse(pasado.clave == mas.first().clave)
    }

    @Test fun cobroDoble() {
        val txs = listOf(gasto("1", 50_000, "2026-12-05", "Pizza"), gasto("2", 50_000, "2026-12-06", "PIZZA"))
        assertEquals(listOf("¿Te cobraron dos veces?"), detectar(txs).map { it.titulo })
        assertTrue(detectar(listOf(txs[0], gasto("2", 50_000, "2026-12-07", "PIZZA"))).isEmpty()) // dos días después
        assertTrue(detectar(listOf(gasto("1", 5_000, "2026-12-06", "Peaje"), gasto("2", 5_000, "2026-12-06", "Peaje"))).isEmpty())
    }

    @Test fun gastoRaro() {
        val previos = (1..4).map { gasto("p$it", 50_000, "2026-11-0$it", "Colmado") }
        assertEquals(listOf("Gasto más alto de lo normal"), detectar(previos + gasto("n", 150_000, "2026-12-06", "Colmado")).map { it.titulo })
        assertTrue(detectar(previos.take(3) + gasto("n", 150_000, "2026-12-06", "Colmado")).isEmpty())
    }

    @Test fun tarjetaYSincronizacion() {
        val l = detectar(emptyList(), listOf(CorteTarjeta("c", 100_000, "2026-12-08")), sync = 3_600_000)
        assertEquals(listOf("La tarjeta vence mañana", "Más de un día sin sincronizar"), l.map { it.titulo })
        assertTrue(detectar(emptyList(), sync = 99L * 3_600_000).isEmpty())
    }

    @Test fun sinDisponible() {
        val l = detectar(listOf(gasto("1", 500_000, "2026-12-01")), cfg = mapOf("ingreso_quincena_30" to "1000"))
        assertEquals("No te queda disponible", l.first().titulo)
    }
}
