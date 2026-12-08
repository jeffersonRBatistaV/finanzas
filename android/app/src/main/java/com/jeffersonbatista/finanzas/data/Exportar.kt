package com.jeffersonbatista.finanzas.data

import com.jeffersonbatista.finanzas.data.local.Categoria
import com.jeffersonbatista.finanzas.data.local.Transaccion
import com.jeffersonbatista.finanzas.dominio.centavosEnPesos

/** CSV de movimientos (UTF-8 con BOM para que Excel respete los acentos). */
object Exportar {
    private val TIPOS = mapOf(
        "gasto" to "Gasto", "reembolso" to "Reembolso", "ingreso" to "Ingreso",
        "pago_tarjeta" to "Pago a la tarjeta", "consumo_credito" to "Consumo con crédito",
    )

    private fun celda(v: String): String =
        if (v.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + v.replace("\"", "\"\"") + "\"" else v

    fun csv(txs: List<Transaccion>, cats: List<Categoria>): String {
        val nombres = cats.associate { it.id to it.nombre }
        val filas = txs.filter { !it.borrado }.sortedWith(compareByDescending<Transaccion> { it.fecha }.thenBy { it.comercio })
        return buildString {
            append('﻿')
            append("Fecha,Tipo,Comercio,Categoría,Monto,Moneda,Origen,Duplicado,Nota\r\n")
            filas.forEach { t ->
                append(
                    listOf(
                        t.fecha,
                        TIPOS[t.tipo] ?: t.tipo,
                        t.comercio,
                        t.categoriaId?.let { nombres[it] ?: it }.orEmpty(),
                        centavosEnPesos(t.montoCentavos),
                        t.moneda,
                        t.fuente,
                        if (t.duplicadoDe != null) "sí" else "",
                        t.nota,
                    ).joinToString(",") { celda(it) },
                )
                append("\r\n")
            }
        }
    }
}
