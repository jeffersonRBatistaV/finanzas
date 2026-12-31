package com.jeffersonbatista.finanzas.dominio

import kotlin.math.roundToLong

data class PlanTarjeta(val meses: Int, val intereses: Long)

/** Cuánto se tarda en pagar la tarjeta con un pago fijo al mes y sin usarla más. */
object SalirTarjeta {
    private const val MAX_MESES = 600

    /** null si el pago no alcanza ni para los intereses: así la deuda no termina nunca. */
    fun plan(deuda: Long, pagoMensual: Long, tasaAnual: Double): PlanTarjeta? {
        var saldo = deuda
        var intereses = 0L
        var meses = 0
        while (saldo > 0L) {
            val interes = (saldo * tasaAnual / 1200).roundToLong()
            if (pagoMensual <= interes || meses >= MAX_MESES) return null
            intereses += interes
            saldo += interes - pagoMensual
            meses++
        }
        return PlanTarjeta(meses, intereses)
    }
}
