package com.jeffersonbatista.finanzas.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CalculadoraTest {
    @Test fun restaLoApartadoDeLosIngresos() {
        val r = Calculadora.calcular(Simulacion(40_000_00, 40_000_00, 15_000_00, 10_000_00, 5_000_00))
        assertEquals(50_000_00L, r.mes)
        assertEquals(25_000_00L, r.quincena)
        assertEquals(Math.round(50_000_00 / (365.0 / 12)), r.dia)
    }

    @Test fun avisaSiNoAlcanza() {
        val r = Calculadora.calcular(Simulacion(10_000_00, 0, 15_000_00, 0, 0))
        assertEquals(-5_000_00L, r.mes)
        assertFalse(r.alcanza)
    }

    @Test fun laBarraCreceConElValor() {
        assertEquals(200_000_00L, Calculadora.maximo(40_000_00, 200_000_00, 500_00))
        assertEquals(300_000_00L, Calculadora.maximo(150_000_00, 200_000_00, 500_00))
        assertEquals(1_500_00L, Calculadora.redondear(1_320_00f, 500_00))
    }
}
