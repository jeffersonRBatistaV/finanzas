package com.jeffersonbatista.finanzas.dominio

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * Mismo gasto que llega por fuentes distintas (banco, recibo de PayPal, notificación).
 * Es la misma regla que el servidor; el servidor tiene la última palabra al sincronizar.
 */
data class Candidato(
    val id: String,
    val montoCentavos: Long,
    val moneda: String,
    val fecha: LocalDate,
    val comercio: String,
    val alias: String,
    val fuente: String,
)

object Duplicados {
    const val DIAS_TOLERANCIA = 1L
    private const val TOLERANCIA_CAMBIO = 0.08
    private val FUENTES_PAYPAL = setOf("paypal_correo", "paypal_notif")

    private fun nombres(c: Candidato) =
        listOf(c.comercio, c.alias).filter { it.isNotBlank() }.map { sinPasarela(normalizar(it)) }

    private fun similitud(a: String, b: String): Double {
        // Coeficiente de Dice sobre pares de letras: rápido y suficiente para nombres cortos.
        if (a.length < 2 || b.length < 2) return if (a == b) 1.0 else 0.0
        val pa = a.windowed(2).groupingBy { it }.eachCount()
        val pb = b.windowed(2).groupingBy { it }.eachCount()
        val comunes = pa.entries.sumOf { (k, v) -> minOf(v, pb[k] ?: 0) }
        return 2.0 * comunes / (a.length - 1 + b.length - 1)
    }

    private fun parecidos(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        if (a in b || b in a) return true
        val palabrasB = b.split(" ")
        if (a.split(" ").any { p -> p.length >= 5 && palabrasB.any { similitud(p, it) >= 0.7 } }) return true
        return similitud(a, b) >= 0.6
    }

    fun comerciosParecidos(a: Candidato, b: Candidato): Boolean =
        nombres(a).any { x -> nombres(b).any { y -> parecidos(x, y) } }

    private fun relacionPaypal(a: Candidato, b: Candidato) =
        (a.fuente in FUENTES_PAYPAL && esPaypal(b.comercio)) ||
            (b.fuente in FUENTES_PAYPAL && esPaypal(a.comercio))

    fun montosEquivalentes(a: Candidato, b: Candidato, tasa: Double): Boolean {
        if (a.moneda == b.moneda) return a.montoCentavos == b.montoCentavos
        val (usd, dop) = if (a.moneda == "USD") a to b else b to a
        if (usd.moneda != "USD" || dop.moneda != "DOP" || dop.montoCentavos <= 0) return false
        return abs(usd.montoCentavos * tasa - dop.montoCentavos) / dop.montoCentavos <= TOLERANCIA_CAMBIO
    }

    fun esDuplicado(nuevo: Candidato, existente: Candidato, tasa: Double): Boolean {
        if (nuevo.id == existente.id) return false
        if (nuevo.fuente == existente.fuente && nuevo.fuente != "paypal_notif") return false
        if (abs(ChronoUnit.DAYS.between(nuevo.fecha, existente.fecha)) > DIAS_TOLERANCIA) return false
        if (nuevo.moneda != existente.moneda) {
            val ambosPaypal = nuevo.fuente in FUENTES_PAYPAL && existente.fuente in FUENTES_PAYPAL
            if (!relacionPaypal(nuevo, existente) && !ambosPaypal) return false
            return montosEquivalentes(nuevo, existente, tasa) &&
                (relacionPaypal(nuevo, existente) || comerciosParecidos(nuevo, existente))
        }
        if (nuevo.montoCentavos != existente.montoCentavos) return false
        return comerciosParecidos(nuevo, existente) || relacionPaypal(nuevo, existente)
    }

    fun buscarOriginal(nuevo: Candidato, existentes: List<Candidato>, tasa: Double): Candidato? =
        existentes.firstOrNull { esDuplicado(nuevo, it, tasa) }
}
