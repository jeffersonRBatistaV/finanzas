package com.jeffersonbatista.finanzas.dominio

import com.jeffersonbatista.finanzas.data.local.AporteAhorro
import com.jeffersonbatista.finanzas.data.local.Categoria
import com.jeffersonbatista.finanzas.data.local.CorteTarjeta
import com.jeffersonbatista.finanzas.data.local.Meta
import com.jeffersonbatista.finanzas.data.local.Transaccion
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Cuánto se puede gastar hoy, ya descontados el ahorro y los pagos. */
data class EstadoLimite(
    /** false si no hay ingresos configurados: no se puede calcular. */
    val activo: Boolean,
    val limiteHoy: Long,
    val gastadoHoy: Long,
    /** Lo que queda hasta el cobro después de apartar los compromisos. Puede ser negativo. */
    val libre: Long,
    val diasRestantes: Int,
    /** Límite de mañana si hoy no gastas más. */
    val limiteManana: Long,
    /** Lo que has dejado de gastar: la alcancía de la quincena. */
    val alcancia: Long,
    /** Días seguidos (sin contar hoy) dentro del límite. */
    val racha: Int,
    /** Días ya terminados de la quincena que cerraron dentro del límite. */
    val diasDentro: Int = 0,
    /** Cada día ya terminado de la quincena: true si cerró dentro del límite. */
    val cierres: Map<LocalDate, Boolean> = emptyMap(),
) {
    val quedaHoy: Long get() = limiteHoy - gastadoHoy
    val pasado: Boolean get() = activo && quedaHoy < 0L
}

object Limite {
    /** Qué pasa con el límite de hoy si gastas [monto]. */
    fun efecto(l: EstadoLimite, monto: Long): String {
        val queda = l.quedaHoy - monto
        return if (queda >= 0L) "Hoy te quedarán ${pesosEnteros(queda)}." else "Te pasarás por ${pesosEnteros(-queda)} del límite de hoy."
    }

    /**
     * Cada día arranca con (lo que queda ÷ días que faltan), pero nunca sube por lo que no gastaste:
     * esa diferencia se guarda. Si te pasas, los días siguientes bajan. El dinero que entra
     * (ingresos extra y reembolsos) sí lo sube, repartido entre los días que faltan.
     */
    fun calcular(
        q: Quincena, hoy: LocalDate, ingreso: Long, comprometido: Long,
        entradas: Map<LocalDate, Long>, gastos: Map<LocalDate, Long>,
    ): EstadoLimite {
        val activo = ingreso > 0L || entradas.values.any { it > 0L }
        val ultimo = if (hoy.isAfter(q.fin)) q.fin else hoy
        var saldo = ingreso - comprometido
        var limite = -1L
        var racha = 0
        var dentro = 0
        val cierres = LinkedHashMap<LocalDate, Boolean>()
        var d = q.inicio
        while (true) {
            val dias = ChronoUnit.DAYS.between(d, q.fin) + 1
            val entra = entradas[d] ?: 0L
            saldo += entra
            val posible = maxOf(saldo, 0L) / dias
            limite = if (limite < 0L) posible else minOf(limite + entra / dias, posible)
            if (!d.isBefore(ultimo)) break
            val g = gastos[d] ?: 0L
            racha = if (g <= limite) racha + 1 else 0
            if (g <= limite) dentro++
            cierres[d] = g <= limite
            saldo -= g
            d = d.plusDays(1)
        }
        val gastadoHoy = gastos[d] ?: 0L
        // En una quincena ya cerrada, el último día también cuenta
        if (hoy.isAfter(q.fin)) {
            if (gastadoHoy <= limite) dentro++
            cierres[d] = gastadoHoy <= limite
        }
        val libre = saldo - gastadoHoy
        val dias = (ChronoUnit.DAYS.between(d, q.fin) + 1).toInt()
        val manana = if (dias > 1) minOf(limite, maxOf(libre, 0L) / (dias - 1)) else 0L
        val alcancia = maxOf(libre - maxOf(limite - gastadoHoy, 0L) - manana * (dias - 1), 0L)
        return EstadoLimite(activo, limite, gastadoHoy, libre, dias, manana, alcancia, racha, dentro, cierres)
    }
}

/** Todos los datos de la app en un momento, con los cálculos que los cruzan. */
data class Foto(
    val categorias: List<Categoria>,
    val transacciones: List<Transaccion>,
    val cortes: List<CorteTarjeta>,
    val aportes: List<AporteAhorro>,
    val metas: List<Meta>,
    val config: Map<String, String>,
) {
    val presupuesto: Presupuesto = Presupuesto.desde(config)
    val pagos: List<PagoFijo> = PagosFijos.desde(config)
    val hayIngresos: Boolean get() = presupuesto.ingreso15 > 0L || presupuesto.ingreso30 > 0L

    fun compromisos(hoy: LocalDate, q: Quincena = Quincena.de(hoy)): List<Compromiso> =
        if (!hayIngresos) emptyList()
        else Compromisos.de(q, hoy, transacciones, metas, aportes, cortes, presupuesto, pagos)

    fun resumen(hoy: LocalDate, q: Quincena = Quincena.de(hoy)): ResumenPanel =
        Calculos.resumen(hoy, categorias, transacciones, cortes, aportes, presupuesto, q, compromisos(hoy, q).sumOf { it.apartado })

    fun limite(hoy: LocalDate, q: Quincena = Quincena.de(hoy)): EstadoLimite {
        val comp = compromisos(hoy, q)
        val ligados = comp.mapNotNull { it.gastoId }.toSet()
        val tasa = presupuesto.tasaUsdDop
        fun suma(filtro: (Transaccion) -> Boolean): Map<LocalDate, Long> = transacciones
            .filter { q.contiene(LocalDate.parse(it.fecha)) && filtro(it) }
            .groupBy { LocalDate.parse(it.fecha) }
            .mapValues { (_, l) -> l.sumOf { Calculos.enPesosDop(it, tasa) } }
        val gastos = suma { Calculos.cuenta(it) && Calculos.esGasto(it) && it.id !in ligados }
        val entradas = suma { !it.borrado && (it.tipo == "ingreso" || (it.tipo == "reembolso" && Calculos.cuenta(it))) }
        val ingreso = if (q.diaCobro == 15) presupuesto.ingreso15 else presupuesto.ingreso30
        return Limite.calcular(q, hoy, ingreso, comp.sumOf { it.monto }, entradas, gastos)
    }
}
