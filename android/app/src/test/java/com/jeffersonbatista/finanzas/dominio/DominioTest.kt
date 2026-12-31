package com.jeffersonbatista.finanzas.dominio

import com.jeffersonbatista.finanzas.data.local.AporteAhorro
import com.jeffersonbatista.finanzas.data.local.Categoria
import com.jeffersonbatista.finanzas.data.local.CorteTarjeta
import com.jeffersonbatista.finanzas.data.local.Transaccion
import com.jeffersonbatista.finanzas.notif.Recordatorios
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

private fun d(s: String) = LocalDate.parse(s)

class QuincenaTest {
    private fun rango(dia: String) = Quincena.de(d(dia)).let { it.inicio.toString() to it.fin.toString() }

    @Test fun limites() {
        assertEquals("2026-11-30" to "2026-12-14", rango("2026-12-07"))
        assertEquals("2026-11-30" to "2026-12-14", rango("2026-12-14"))
        assertEquals("2026-12-15" to "2026-12-29", rango("2026-12-15"))
        assertEquals("2026-12-30" to "2027-01-14", rango("2026-12-31"))
        assertEquals("2026-12-30" to "2027-01-14", rango("2027-01-03"))
        assertEquals("2027-02-15" to "2027-02-27", rango("2027-02-27"))
        assertEquals("2027-02-28" to "2027-03-14", rango("2027-02-28"))
        assertEquals("2028-02-29" to "2028-03-14", rango("2028-02-29"))
    }

    @Test fun contiguas() {
        var q = Quincena.de(d("2026-01-01"))
        repeat(60) {
            val s = q.siguiente()
            assertEquals(q.fin.plusDays(1), s.inicio)
            assertEquals(q, s.anterior())
            q = s
        }
    }

    @Test fun diaCobro() {
        assertEquals(15, Quincena.de(d("2026-12-20")).diaCobro)
        assertEquals(30, Quincena.de(d("2026-12-05")).diaCobro)
    }
}

class CategorizarTest {
    private val reglas = listOf(
        ReglaComercio("SHELL", "combustible"), ReglaComercio("ISL", "combustible"),
        ReglaComercio("UBER EATS", "comida"), ReglaComercio("UBER", "transporte"),
        ReglaComercio("DEEPSEE", "digitales"), ReglaComercio("OLE", "compras"),
    )

    @Test fun reglas() {
        assertEquals("combustible", categorizar("ESTACION SHELL NACO", reglas))
        assertEquals("combustible", categorizar("ISLA VERON", reglas))
        assertEquals("comida", categorizar("UBER*EATS", reglas))
        assertEquals("transporte", categorizar("UBER *TRIP", reglas))
        assertEquals("digitales", categorizar("PAYPAL *DEEPSEERWEA", reglas))
        assertEquals("otros", categorizar("MISLA SRL", reglas))
        assertEquals("otros", categorizar("Petróleo", reglas))
        assertEquals("compras", categorizar("Olé Supermercado", reglas))
    }

    @Test fun normaliza() {
        assertEquals("UBER EATS", normalizar(" Uber*Eats "))
        assertEquals("CAFE", normalizar("Café"))
        assertEquals("DEEPSEERWEA", sinPasarela(normalizar("PAYPAL *DEEPSEERWEA")))
    }
}

class DuplicadosTest {
    private fun c(id: String, monto: Long, fecha: String, comercio: String, fuente: String, moneda: String = "DOP", alias: String = "") =
        Candidato(id, monto, moneda, d(fecha), comercio, alias, fuente)

    @Test fun paypalContraBanco() {
        val banco = c("a", 34319, "2026-12-07", "PAYPAL DEEPSEERWEA", "popular")
        assertTrue(Duplicados.esDuplicado(c("b", 34319, "2026-12-08", "Hangzhou DeepSeek", "paypal_notif"), banco, 62.0))
        assertTrue(Duplicados.esDuplicado(c("b", 530, "2026-12-07", "Hangzhou DeepSeek", "paypal_notif", "USD"), banco, 62.0))
        assertFalse(Duplicados.esDuplicado(c("b", 900, "2026-12-07", "Hangzhou DeepSeek", "paypal_notif", "USD"), banco, 62.0))
    }

    @Test fun mismaFuenteNoEsDuplicado() {
        val a = c("a", 50000, "2026-12-07", "SHELL", "popular")
        assertFalse(Duplicados.esDuplicado(c("b", 50000, "2026-12-07", "SHELL", "popular"), a, 62.0))
    }

    @Test fun manualParecido() {
        val a = c("a", 50000, "2026-12-07", "ESTACION SHELL NACO", "popular")
        assertTrue(Duplicados.esDuplicado(c("b", 50000, "2026-12-07", "Shell", "manual"), a, 62.0))
        assertFalse(Duplicados.esDuplicado(c("b", 50000, "2026-12-07", "Farmacia Carol", "manual"), a, 62.0))
        assertFalse(Duplicados.esDuplicado(c("b", 50000, "2026-12-10", "Shell", "manual"), a, 62.0))
    }
}

class PayPalNotifTest {
    @Test fun formatos() {
        assertEquals(PayPalNotif.Pago(530, "USD", "Hangzhou DeepSeek Ar"), PayPalNotif.parsear("Ha pagado \$5.30 USD a Hangzhou DeepSeek Ar..."))
        assertEquals(PayPalNotif.Pago(34319, "DOP", "Namecheap, Inc"), PayPalNotif.parsear("Pagaste RD\$343.19 a Namecheap, Inc"))
        assertEquals(PayPalNotif.Pago(1250, "USD", "Namecheap"), PayPalNotif.parsear("You paid \$12.50 USD to Namecheap."))
        assertEquals(PayPalNotif.Pago(530, "USD", "DeepSeek"), PayPalNotif.parsear("Pago enviado Envió US\$5,30 a DeepSeek con Visa"))
        assertEquals(PayPalNotif.Pago(123456, "USD", "Tienda"), PayPalNotif.parsear("Pagó \$1,234.56 USD a Tienda"))
    }

    @Test fun ignora() {
        assertNull(PayPalNotif.parsear("Recibiste \$20.00 USD de Juan"))
        assertNull(PayPalNotif.parsear("Juan te envió \$20.00 USD"))
        assertNull(PayPalNotif.parsear("Inicia sesión para ver tus ofertas"))
        assertNull(PayPalNotif.parsear("Reembolso de \$5.30 USD de DeepSeek"))
    }
}

class DineroTest {
    @Test fun formato() {
        assertEquals("RD$1,234.56", pesos(123456))
        assertEquals("RD$4,750", pesos(475000, compacto = true))
        assertEquals("US$5.30", pesos(530, "USD"))
        assertEquals("-RD$10.00", pesos(-1000))
    }

    @Test fun lectura() {
        assertEquals(123456L, aCentavos("1,234.56"))
        assertEquals(500L, aCentavos("5"))
        assertEquals(50L, aCentavos("0.5"))
        assertNull(aCentavos("abc"))
        assertEquals("4750", centavosEnPesos(475000))
    }
}

class ResumenTest {
    private val cats = listOf(
        Categoria("combustible", "Combustible", 475000, 0),
        Categoria("vehiculo", "Vehículo", null, 1),
        Categoria("otros", "Otros", 100000, 2),
    )

    private fun tx(id: String, tipo: String, monto: Long, fecha: String, cat: String? = "combustible", dup: String? = null, moneda: String = "DOP") =
        Transaccion(id = id, tipo = tipo, montoCentavos = monto, moneda = moneda, fecha = fecha, categoriaId = cat, duplicadoDe = dup)

    @Test fun calculaPanel() {
        val p = Presupuesto(ingreso30 = 2_000_000)
        val txs = listOf(
            tx("1", "gasto", 400_000, "2026-12-01"),
            tx("2", "gasto", 400_000, "2026-12-01", dup = "1"),           // duplicado: no cuenta
            tx("3", "consumo_credito", 999_999, "2026-12-02"),             // crédito: no cuenta
            tx("4", "gasto", 1_200_000, "2026-12-03", cat = "vehiculo"),
            tx("5", "reembolso", 1_200_000, "2026-12-04", cat = "vehiculo"),
            tx("6", "gasto", 1_000, "2026-12-05", cat = "otros", moneda = "USD"), // US$10 = RD$620
            tx("7", "gasto", 50_000, "2026-11-20"),                         // otra quincena
        )
        val r = Calculos.resumen(d("2026-12-07"), cats, txs, emptyList(), emptyList(), p, apartado = 150_000)
        val porId = r.categorias.associateBy { it.categoria.id }
        assertEquals(400_000L, porId["combustible"]!!.gastadoCentavos)
        assertEquals(Nivel.AVISO, porId["combustible"]!!.nivel)
        assertEquals(0L, porId["vehiculo"]!!.gastadoCentavos)
        assertEquals(62_000L, porId["otros"]!!.gastadoCentavos)
        assertEquals(2_000_000L - 150_000 - 462_000, r.disponible)
    }

    @Test fun tarjetaYAhorro() {
        val p = Presupuesto()
        val cortes = listOf(CorteTarjeta("c", 6_269_035, "2026-11-24"))
        val txs = listOf(tx("p", "pago_tarjeta", 1_200_000, "2026-11-22", cat = null))
        val t = Calculos.tarjeta(cortes, txs, p)
        assertEquals(5_069_035L, t.balanceEstimado)
        assertEquals(5, t.mesesRestantes)

        val a = Calculos.ahorro(listOf(AporteAhorro("a", "2026-12-16", 275_000)), p, d("2026-12-16"))
        assertEquals(7, a.mesesRestantes)
        assertEquals(d("2027-07-16"), a.fechaEstimada)
    }

    @Test fun elAvisoDelBancoYaDescuentaLosPagosAnteriores() {
        val cortes = listOf(CorteTarjeta("c", 2_000_000, "2026-12-25"))
        val txs = listOf(
            tx("a", "pago_tarjeta", 1_500_000, "2026-12-19", cat = null),   // antes del aviso: ya descontado
            tx("b", "consumo_credito", 1_000_000, "2026-12-20"),
            tx("c", "pago_tarjeta", 600_000, "2026-12-31", cat = null),
        )
        assertEquals(2_400_000L, Calculos.tarjeta(cortes, txs, Presupuesto()).balanceEstimado)
    }

    @Test fun balanceAjustadoSumaConsumosYRestaPagosPosteriores() {
        val antes = listOf(
            tx("a", "consumo_credito", 50_000, "2026-12-30"),
            tx("b", "pago_tarjeta", 600_000, "2026-12-31", cat = null),
        )
        val b = BalanceTarjeta.nuevo(3_000_050, d("2026-12-31"), antes)
        val p = Presupuesto.desde(mapOf(BalanceTarjeta.CLAVE to b.escribir()))
        assertEquals(3_000_050L, Calculos.tarjeta(emptyList(), antes, p).balanceEstimado)
        val despues = antes + listOf(
            tx("c", "consumo_credito", 10_000, "2026-12-31"),
            tx("d", "consumo_credito", 100, "2027-01-02", moneda = "USD"),
            tx("e", "pago_tarjeta", 100_000, "2027-01-03", cat = null),
        )
        assertEquals(3_000_050L + 10_000 + 6_200 - 100_000, Calculos.tarjeta(emptyList(), despues, p).balanceEstimado)
        assertEquals(null, Presupuesto.desde(mapOf(BalanceTarjeta.CLAVE to "roto")).balanceTarjeta)
    }

    @Test fun elCreditoCuentaComoGastoSinTocarLoViejo() {
        assertTrue(Calculos.cuenta(tx("a", "consumo_credito", 100, "2026-12-28")))
        assertFalse(Calculos.cuenta(tx("b", "consumo_credito", 100, "2026-12-27")))
        assertFalse(Calculos.cuenta(tx("c", "consumo_credito", 100, "2026-12-30").copy(duplicadoDe = "x")))
    }

    @Test fun niveles() {
        assertEquals(Nivel.OK, Calculos.nivel(79, 100).second)
        assertEquals(Nivel.AVISO, Calculos.nivel(80, 100).second)
        assertEquals(Nivel.AVISO, Calculos.nivel(100, 100).second)
        assertEquals(Nivel.EXCEDIDO, Calculos.nivel(101, 100).second)
        assertEquals(Nivel.OK, Calculos.nivel(5000, null).second)
    }
}

class RecordatoriosTest {
    @Test fun proximaFecha() {
        val internet = Recordatorios.lista().first { it.clave == "internet-0" }
        assertEquals(LocalDateTime.parse("2027-01-04T09:00"), Recordatorios.proxima(internet, LocalDateTime.parse("2026-12-07T10:00")))
        val cobro30 = Recordatorios.lista().first { it.clave == "cobro-30" }
        assertEquals(LocalDateTime.parse("2027-02-28T17:30"), Recordatorios.proxima(cobro30, LocalDateTime.parse("2027-02-01T00:00")))
        val ultimo = Recordatorios.lista().first { it.clave == "revision-mes" }
        assertEquals(LocalDateTime.parse("2026-12-31T17:30"), Recordatorios.proxima(ultimo, LocalDateTime.parse("2026-12-07T00:00")))
    }
}
