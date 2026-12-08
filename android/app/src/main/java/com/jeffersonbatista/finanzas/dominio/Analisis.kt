package com.jeffersonbatista.finanzas.dominio

import com.jeffersonbatista.finanzas.data.local.Categoria
import com.jeffersonbatista.finanzas.data.local.Transaccion
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToLong

/** Ritmo de gasto de la quincena: cuánto puedes gastar por día y hacia dónde vas. */
data class Ritmo(
    val diasTotales: Int,
    val diasTranscurridos: Int,
    val diasRestantes: Int,
    /** Disponible repartido entre los días que faltan (incluido hoy). */
    val porDia: Long,
    /** Gasto esperado al cierre si sigues al ritmo actual. */
    val proyeccion: Long,
    /** Lo que se podía gastar en la quincena (ingreso − apartado). */
    val gastable: Long,
    /** Lo que "tocaba" haber gastado hasta hoy con un ritmo parejo. */
    val ideal: Long,
)

data class TotalQuincena(val quincena: Quincena, val gastado: Long, val ingreso: Long)

data class Recurrente(
    val comercio: String,
    val montoTipico: Long,
    val veces: Int,
    val ultima: LocalDate,
    val proxima: LocalDate,
    val categoriaId: String?,
    /** Último cobro si subió más de 5 % sobre el habitual; null si no. */
    val subioA: Long? = null,
)

data class Comercio(val nombre: String, val total: Long, val veces: Int)

data class CambioCategoria(val categoria: Categoria, val actual: Long, val anterior: Long) {
    val diferencia: Long get() = actual - anterior
}

enum class Tono { BUENO, NEUTRO, ALERTA }

data class Hallazgo(val texto: String, val tono: Tono)

object Analisis {

    fun ritmo(q: Quincena, hoy: LocalDate, gastado: Long, gastable: Long): Ritmo {
        val total = ChronoUnit.DAYS.between(q.inicio, q.fin).toInt() + 1
        val dentro = q.contiene(hoy)
        val transcurridos = when {
            hoy.isAfter(q.fin) -> total
            !dentro -> 0
            else -> ChronoUnit.DAYS.between(q.inicio, hoy).toInt() + 1
        }
        val restantes = if (dentro) total - transcurridos + 1 else if (hoy.isBefore(q.inicio)) total else 0
        val disponible = gastable - gastado
        val porDia = if (restantes > 0) maxOf(disponible, 0) / restantes else 0
        val proyeccion = if (transcurridos > 0) (gastado.toDouble() / transcurridos * total).roundToLong() else gastado
        val ideal = (gastable.toDouble() * transcurridos / total).roundToLong()
        return Ritmo(total, transcurridos, restantes, porDia, proyeccion, gastable, ideal)
    }

    private fun neto(t: Transaccion, tasa: Double) =
        (if (t.tipo == "reembolso") -1 else 1) * Calculos.enPesosDop(t, tasa)

    fun totalDe(txs: List<Transaccion>, q: Quincena, tasa: Double): Long =
        txs.filter { Calculos.cuenta(it) && q.contiene(LocalDate.parse(it.fecha)) }.sumOf { neto(it, tasa) }

    /** Las últimas [n] quincenas hasta [hasta] (incluida), de la más vieja a la más nueva. */
    fun historial(txs: List<Transaccion>, hasta: Quincena, p: Presupuesto, n: Int = 6): List<TotalQuincena> {
        val qs = generateSequence(hasta) { it.anterior() }.take(n).toList().reversed()
        return qs.map { q ->
            val ingreso = if (q.diaCobro == 15) p.ingreso15 else p.ingreso30
            TotalQuincena(q, maxOf(totalDe(txs, q, p.tasaUsdDop), 0), ingreso + Calculos.ingresosExtra(txs, q, p.tasaUsdDop))
        }
    }

    /** Gasto por día de la quincena (para el calendario y el gráfico diario). */
    fun porDia(txs: List<Transaccion>, q: Quincena, tasa: Double): Map<LocalDate, Long> =
        txs.filter { Calculos.cuenta(it) && q.contiene(LocalDate.parse(it.fecha)) }
            .groupBy { LocalDate.parse(it.fecha) }
            .mapValues { (_, l) -> l.sumOf { neto(it, tasa) } }

    fun comparacion(cats: List<Categoria>, txs: List<Transaccion>, q: Quincena, tasa: Double): List<CambioCategoria> {
        val ahora = Calculos.gastoPorCategoria(txs, q, tasa)
        val antes = Calculos.gastoPorCategoria(txs, q.anterior(), tasa)
        return cats.filter { !it.borrado }.map { CambioCategoria(it, maxOf(ahora[it.id] ?: 0, 0), maxOf(antes[it.id] ?: 0, 0)) }
            .filter { it.actual > 0 || it.anterior > 0 }
            .sortedByDescending { abs(it.diferencia) }
    }

    fun topComercios(txs: List<Transaccion>, q: Quincena, tasa: Double, n: Int = 5): List<Comercio> =
        txs.filter { Calculos.cuenta(it) && it.tipo == "gasto" && q.contiene(LocalDate.parse(it.fecha)) && it.comercio.isNotBlank() }
            .groupBy { claveComercio(it.comercio) }
            .map { (_, l) -> Comercio(l.first().comercio, l.sumOf { Calculos.enPesosDop(it, tasa) }, l.size) }
            .sortedByDescending { it.total }
            .take(n)

    fun claveComercio(c: String): String = sinPasarela(normalizar(c))

    /**
     * Cargos que se repiten cada mes (suscripciones, servicios): el mismo comercio con un monto
     * parecido (±15 %) en al menos 2 meses distintos, separados entre 20 y 40 días.
     */
    fun recurrentes(txs: List<Transaccion>, tasa: Double, hoy: LocalDate): List<Recurrente> =
        txs.filter { Calculos.cuenta(it) && it.tipo == "gasto" && it.comercio.isNotBlank() }
            .groupBy { claveComercio(it.comercio) }
            .mapNotNull { (_, l) ->
                val orden = l.sortedBy { it.fecha }
                val montos = orden.map { Calculos.enPesosDop(it, tasa) }
                val tipico = montos.sorted()[montos.size / 2]
                val parecidos = orden.filter { abs(Calculos.enPesosDop(it, tasa) - tipico) <= tipico * 0.15 }
                val fechas = parecidos.map { LocalDate.parse(it.fecha) }.distinct()
                if (fechas.size < 2) return@mapNotNull null
                val meses = fechas.map { it.year * 12 + it.monthValue }.distinct()
                if (meses.size < 2) return@mapNotNull null
                val saltos = fechas.zipWithNext { a, b -> ChronoUnit.DAYS.between(a, b) }
                val mensuales = saltos.count { it in 20..40 }
                if (mensuales * 2 < saltos.size) return@mapNotNull null
                val ultima = fechas.last()
                // Si ya no aparece en ~2 meses, se dejó de pagar
                if (ChronoUnit.DAYS.between(ultima, hoy) > 70) return@mapNotNull null
                var proxima = ultima.plusMonths(1)
                while (proxima.isBefore(hoy)) proxima = proxima.plusMonths(1)
                val ultimoMonto = Calculos.enPesosDop(parecidos.last(), tasa)
                val previos = parecidos.dropLast(1).map { Calculos.enPesosDop(it, tasa) }.sorted()
                val habitual = if (previos.isNotEmpty()) previos[previos.size / 2] else tipico
                Recurrente(
                    parecidos.last().comercio, habitual, parecidos.size, ultima, proxima, parecidos.last().categoriaId,
                    subioA = ultimoMonto.takeIf { it > habitual * 105 / 100 },
                )
            }
            .sortedByDescending { it.montoTipico }

    /** Frases cortas que explican la quincena, de la más importante a la menos. */
    fun hallazgos(
        resumen: ResumenPanel,
        ritmo: Ritmo,
        cambios: List<CambioCategoria>,
        recurrentes: List<Recurrente>,
        hoy: LocalDate,
    ): List<Hallazgo> {
        val h = mutableListOf<Hallazgo>()
        if (ritmo.gastable > 0 && ritmo.diasTranscurridos in 2 until ritmo.diasTotales) {
            val dif = ritmo.proyeccion - ritmo.gastable
            if (dif > 0) {
                h += Hallazgo("A este ritmo te pasarás por ${pesos(dif, compacto = true)} al cierre. Puedes gastar ${pesos(ritmo.porDia, compacto = true)} por día.", Tono.ALERTA)
            } else {
                h += Hallazgo("Vas bien: a este ritmo cerrarás con ${pesos(-dif, compacto = true)} de sobra.", Tono.BUENO)
            }
        }
        resumen.categorias.filter { it.nivel == Nivel.EXCEDIDO }.forEach {
            val tope = it.categoria.topeCentavos ?: 0
            h += Hallazgo("${it.categoria.nombre}: ${pesos(it.gastadoCentavos - tope, compacto = true)} por encima del tope.", Tono.ALERTA)
        }
        cambios.firstOrNull { it.anterior > 0 && it.diferencia > 0 && it.diferencia * 4 >= it.anterior }?.let {
            val pct = it.diferencia * 100 / it.anterior
            h += Hallazgo("${it.categoria.nombre} sube $pct % frente a la quincena pasada.", Tono.NEUTRO)
        }
        cambios.firstOrNull { it.anterior > 0 && it.diferencia < 0 && -it.diferencia * 4 >= it.anterior }?.let {
            h += Hallazgo("${it.categoria.nombre} baja ${pesos(-it.diferencia, compacto = true)} frente a la quincena pasada.", Tono.BUENO)
        }
        recurrentes.filter { it.subioA != null }.forEach {
            h += Hallazgo("${it.comercio} subió de ${pesos(it.montoTipico, compacto = true)} a ${pesos(it.subioA!!, compacto = true)}.", Tono.ALERTA)
        }
        recurrentes.filter { !it.proxima.isAfter(hoy.plusDays(3)) }.forEach {
            h += Hallazgo("${it.comercio} cobra ~${pesos(it.montoTipico, compacto = true)} el ${it.proxima.dayOfMonth}.", Tono.NEUTRO)
        }
        if (resumen.sinCategoria > 0) {
            h += Hallazgo("${resumen.sinCategoria} gasto(s) sin categoría: clasifícalos para que los topes sean exactos.", Tono.NEUTRO)
        }
        return h
    }
}
