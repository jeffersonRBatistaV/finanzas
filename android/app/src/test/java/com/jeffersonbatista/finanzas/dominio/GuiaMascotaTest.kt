package com.jeffersonbatista.finanzas.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GuiaMascotaTest {
    private val dia = LocalDate.parse("2026-12-10")

    private fun mascota(hambre: Int, xp: Int, vararg tipos: TipoEvento) = EstadoMascota(
        "Ceniza", dia, hambre, xp, tipos.mapIndexed { i, t -> EventoMascota(dia.plusDays(i.toLong()), t, 0, 0, "") },
    )

    private fun limite(queda: Long, activo: Boolean = true) = EstadoLimite(activo, 100_000, 100_000 - queda, 0, 5, 0, 0, 0)

    private fun ahorro(falta: Long) = Compromiso("a", TipoCompromiso.AHORRO, "Ahorro", 100_000, falta, dia)

    @Test fun diceCuantoPuedeGastarYLoQueGana() {
        val g = Guia.de(mascota(50, 30), limite(85_050), listOf(ahorro(100_000)))
        assertEquals("Gasta RD$850 o menos en lo que queda de hoy y mañana come.", g.hoy)
        assertEquals("+7 🍖 · +10 XP", g.efectoHoy)
        assertTrue(g.vaBien)
        assertTrue(g.ahorro!!.contains("RD$1,000"))
        assertFalse(g.ahorroHecho)
    }

    @Test fun siSePasoAvisaDelHambre() {
        val g = Guia.de(mascota(50, 30), limite(-20_000), emptyList())
        assertTrue(g.hoy.contains("RD$200"))
        assertEquals("-18 🍖", g.efectoHoy)
        assertFalse(g.vaBien)
        assertNull(g.ahorro)
    }

    @Test fun sinCobrosNoPrometeNada() {
        val g = Guia.de(mascota(50, 0), limite(0, activo = false), emptyList())
        assertNull(g.efectoHoy)
        assertTrue(g.hoy.contains("Ajustes"))
    }

    @Test fun elSeptimoDiaSumaElBono() {
        val seis = Array(6) { TipoEvento.DIA_BIEN }
        val g = Guia.de(mascota(100, 60, *seis), limite(100), emptyList())
        assertEquals(6, g.racha)
        assertEquals(1, g.faltanRacha)
        assertEquals("+40 XP", g.efectoHoy) // llena: ya no sube la comida
    }

    @Test fun laRachaSeCortaAlPasarse() {
        assertEquals(1, mascota(50, 0, TipoEvento.DIA_BIEN, TipoEvento.DIA_MAL, TipoEvento.AHORRO, TipoEvento.DIA_BIEN).racha)
        assertEquals(0, mascota(50, 0, TipoEvento.DIA_BIEN, TipoEvento.DIA_MAL).racha)
    }

    @Test fun caminosAlProximoNivel() {
        // Nivel 2 con 30 XP: faltan 70 para los 100 del nivel 3
        val g = Guia.de(mascota(50, 30), limite(100), listOf(ahorro(100_000)))
        assertEquals(70, g.faltaXp)
        assertEquals(3, g.nivelSiguiente)
        assertEquals(listOf("Cierra 7 días seguidos dentro del límite", "O cumple el ahorro de la quincena: con eso basta"), g.caminos)
        assertEquals(Etapa.JOVEN, g.etapaSiguiente)
        assertEquals(400 - 30, g.faltaXpEtapa)
        // Con el ahorro hecho solo quedan los días
        assertEquals(1, Guia.de(mascota(50, 30), limite(100), listOf(ahorro(0))).caminos.size)
        // Nivel 6 con 625 XP: faltan 275: el ahorro no basta
        assertTrue(Guia.de(mascota(50, 625), limite(100), listOf(ahorro(1))).caminos[1].contains("y cierra"))
    }

    @Test fun siHoyYaSePasoNoPideCerrarHoy() {
        assertEquals("Cierra hoy dentro del límite", Guia.de(mascota(50, 90), limite(100), emptyList()).caminos.single())
        assertEquals("Cierra mañana dentro del límite", Guia.de(mascota(50, 90), limite(-100), emptyList()).caminos.single())
    }

    @Test fun diasContandoLosBonos() {
        assertEquals(1, Guia.diasPara(10, 0))
        assertEquals(7, Guia.diasPara(100, 0))
        assertEquals(8, Guia.diasPara(101, 0))
        assertEquals(1, Guia.diasPara(40, 6))
    }

    @Test fun elAdultoNoTieneSiguienteEtapa() {
        val g = Guia.de(mascota(50, 2025), limite(100), emptyList())
        assertNull(g.etapaSiguiente)
        assertEquals(0, g.faltaXpEtapa)
    }

    @Test fun celebraCadaCosaUnaVez() {
        val conAhorro = mascota(100, 100, TipoEvento.AHORRO)
        assertEquals(TipoCelebracion.ECLOSION, Guia.celebracion(conAhorro, Etapa.HUEVO, "")!!.tipo)
        assertTrue(Guia.celebracion(conAhorro, Etapa.HUEVO, "")!!.conAhorro)
        assertEquals(TipoCelebracion.AHORRO, Guia.celebracion(conAhorro, Etapa.CRIA, "")!!.tipo)
        assertNull(Guia.celebracion(conAhorro, Etapa.CRIA, Guia.ultimoAhorro(conAhorro)))
        assertEquals(TipoCelebracion.EVOLUCION, Guia.celebracion(mascota(50, 400), Etapa.CRIA, "")!!.tipo)
    }

    @Test fun lasEtapasCoincidenConSusNiveles() {
        assertEquals(listOf(Etapa.HUEVO, Etapa.CRIA, Etapa.CRIA, Etapa.CRIA, Etapa.JOVEN), (1..5).map(Mascota::etapa))
        assertEquals(Etapa.JOVEN, Mascota.etapa(9))
        assertEquals(Etapa.ADULTO, Mascota.etapa(10))
    }
}
