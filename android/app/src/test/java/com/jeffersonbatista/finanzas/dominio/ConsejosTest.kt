package com.jeffersonbatista.finanzas.dominio

import com.jeffersonbatista.finanzas.data.local.Categoria
import com.jeffersonbatista.finanzas.data.local.Meta
import com.jeffersonbatista.finanzas.data.local.Transaccion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ConsejosTest {
    private val hoy = LocalDate.parse("2026-12-09")
    private var n = 0

    private fun gasto(monto: Long, fecha: String, comercio: String = "", cat: String = "comida") =
        Transaccion(id = "g${n++}", tipo = "gasto", montoCentavos = monto, fecha = fecha, comercio = comercio, categoriaId = cat)

    private fun foto(
        txs: List<Transaccion> = emptyList(), tope: Long? = null, metas: List<Meta> = emptyList(),
        config: Map<String, String> = mapOf("ingreso_quincena_15" to "20000", "ingreso_quincena_30" to "20000"),
    ) = Foto(listOf(Categoria("comida", "Comida", tope), Categoria("otros", "Otros")), txs, emptyList(), emptyList(), metas, config)

    private fun textos(f: Foto) = Consejos.todos(f, hoy).map { it.texto }

    @Test fun sinDatosNoInventaNada() {
        assertTrue(Consejos.todos(foto(config = emptyMap()), hoy).isEmpty())
    }

    @Test fun avisaDelRitmoDeGasto() {
        // 10 de 15 días y casi todo gastado
        val mucho = textos(foto(listOf(gasto(1_700_000, "2026-12-03"))))
        assertTrue(mucho.any { it.startsWith("A este ritmo te pasarás") })
        val poco = textos(foto(listOf(gasto(10_000, "2026-12-08"))))
        assertTrue(poco.any { it.startsWith("A este ritmo llegas al cobro") })
    }

    @Test fun sumaLosGastosHormiga() {
        val txs = (1..5).map { gasto(20_000, "2026-12-0$it") }
        assertTrue(textos(foto(txs)).any { it.startsWith("Hiciste 5 gastos") && "1,000" in it })
        assertFalse(textos(foto(txs.take(4))).any { it.startsWith("Hiciste") })
    }

    @Test fun detectaElTopeQueSiempreSePasa() {
        val txs = listOf(gasto(600_000, "2026-11-20"), gasto(600_000, "2026-11-05"))
        assertTrue(textos(foto(txs, tope = 500_000)).any { it.startsWith("Siempre pasas el tope de Comida") })
        assertTrue(textos(foto(txs, tope = 2_000_000)).any { it.startsWith("En Comida te sobra") })
        // Con una sola quincena no hay costumbre que señalar
        assertFalse(textos(foto(txs.take(1), tope = 500_000)).any { it.startsWith("Siempre pasas") })
    }

    @Test fun calculaCuantoSeAdelantaLaMeta() {
        // 10,000 a 1,000 al mes son 10 meses; a 1,500 son 7
        val t = textos(foto(metas = listOf(Meta("viaje", "Viaje", 1_000_000, 100_000))))
        assertTrue(t.any { "Viaje" in it && "3 meses antes" in it })
    }

    @Test fun rotanSinRepetirHastaAgotarlos() {
        val nueve = (1..9).map { Consejo("t$it", "c$it", Tono.NEUTRO) }
        val vistos = (0..2).flatMap { Consejos.elegir(nueve, hoy, it) }
        assertEquals(9, vistos.toSet().size)
        assertEquals(Consejos.elegir(nueve, hoy, 1), Consejos.elegir(nueve, hoy.plusDays(1)))
        assertEquals(nueve.take(2), Consejos.elegir(nueve.take(2), hoy, 5))
    }

    @Test fun intercalaLosTemas() {
        val txs = (1..5).map { gasto(20_000, "2026-12-0$it") }
        val c = Consejos.todos(foto(txs, metas = listOf(Meta("viaje", "Viaje", 1_000_000, 100_000))), hoy)
        val temas = c.map { it.tema }.distinct().size
        assertEquals(temas, c.take(temas).map { it.tema }.distinct().size)
    }
}
