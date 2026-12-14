package com.jeffersonbatista.finanzas.dominio

/** Lo que entra y lo que se aparta cada mes, para ver cuánto queda para gastar. */
data class Simulacion(
    val ingreso15: Long,
    val ingreso30: Long,
    val pagoTarjeta: Long,
    /** Suma de los aportes mensuales de las metas que aún no llegan. */
    val ahorro: Long,
    /** Suma de los pagos fijos activos. */
    val pagosFijos: Long,
)

data class ParaGastar(val mes: Long, val quincena: Long, val dia: Long) {
    val alcanza: Boolean get() = mes >= 0L
}

object Calculadora {
    /** Días promedio de un mes (365 / 12). */
    private const val DIAS_MES = 365.0 / 12

    fun calcular(s: Simulacion): ParaGastar {
        val mes = s.ingreso15 + s.ingreso30 - s.pagoTarjeta - s.ahorro - s.pagosFijos
        return ParaGastar(mes, mes / 2, Math.round(mes / DIAS_MES))
    }

    /** Pasos y tope de una barra de montos: el tope crece con el valor para no quedarse corto. */
    fun maximo(valor: Long, base: Long, paso: Long): Long {
        val m = maxOf(base, valor * 2)
        return (m + paso - 1) / paso * paso
    }

    fun redondear(valor: Float, paso: Long): Long = Math.round(valor / paso) * paso
}
