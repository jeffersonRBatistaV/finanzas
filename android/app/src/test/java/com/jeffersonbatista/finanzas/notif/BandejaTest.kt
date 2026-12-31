package com.jeffersonbatista.finanzas.notif

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

class BandejaTest {
    private val dia = TimeUnit.DAYS.toMillis(1)

    @Test fun recortaPorFechaYCantidadConLoNuevoPrimero() {
        val ahora = 100 * dia
        val l = listOf(
            Aviso(ahora - 31 * dia, "viejo", "", "panel"),
            Aviso(ahora - 2 * dia, "antes", "", "panel"),
            Aviso(ahora, "nuevo", "", "plan"),
        )
        assertEquals(listOf("nuevo", "antes"), Bandeja.recortar(l, ahora).map { it.titulo })

        val muchos = (1..150).map { Aviso(ahora - it * 1000L, "n$it", "", "panel") }
        val r = Bandeja.recortar(muchos, ahora)
        assertEquals(Bandeja.MAXIMO, r.size)
        assertEquals("n1", r.first().titulo)
    }

    @Test fun guardaYLee() {
        val l = listOf(Aviso(5, "Pasaste el tope de Comida", "Llevas RD$5K", "panel"))
        assertEquals(l, Bandeja.leer(Bandeja.escribir(l)))
        assertEquals(emptyList<Aviso>(), Bandeja.leer("no es json"))
    }

    @Test fun cuandoEnPalabras() {
        val hoy = LocalDate.of(2026, 12, 13)
        assertEquals("Hoy, 3:40 p. m.", Bandeja.cuando(LocalDateTime.of(2026, 12, 13, 15, 40), hoy))
        assertEquals("Ayer, 12:05 a. m.", Bandeja.cuando(LocalDateTime.of(2026, 12, 12, 0, 5), hoy))
        assertEquals("1 dic, 12:00 p. m.", Bandeja.cuando(LocalDateTime.of(2026, 12, 1, 12, 0), hoy))
    }
}
