package com.jeffersonbatista.finanzas.dominio

import java.time.LocalDate

/**
 * Quincenas alineadas con los cobros: empiezan el día 15 y el día 30
 * (o el último día del mes si no hay 30). Igual que en el servidor.
 */
data class Quincena(val inicio: LocalDate, val fin: LocalDate) {
    /** 15 o 30: qué cobro financia esta quincena. */
    val diaCobro: Int get() = if (inicio.dayOfMonth == 15) 15 else 30

    fun contiene(d: LocalDate): Boolean = !d.isBefore(inicio) && !d.isAfter(fin)

    fun siguiente(): Quincena = de(fin.plusDays(1))

    fun anterior(): Quincena = de(inicio.minusDays(1))

    companion object {
        fun segundoCobro(anio: Int, mes: Int): LocalDate {
            val primero = LocalDate.of(anio, mes, 1)
            return primero.withDayOfMonth(minOf(30, primero.lengthOfMonth()))
        }

        fun de(d: LocalDate): Quincena {
            val cobroB = segundoCobro(d.year, d.monthValue)
            return when {
                d.dayOfMonth < 15 -> {
                    val prev = d.minusMonths(1)
                    Quincena(segundoCobro(prev.year, prev.monthValue), d.withDayOfMonth(14))
                }
                d.isBefore(cobroB) -> Quincena(d.withDayOfMonth(15), cobroB.minusDays(1))
                else -> Quincena(cobroB, d.plusMonths(1).withDayOfMonth(14))
            }
        }
    }
}
