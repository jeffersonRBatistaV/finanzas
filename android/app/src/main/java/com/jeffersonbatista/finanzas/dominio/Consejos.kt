package com.jeffersonbatista.finanzas.dominio

import com.jeffersonbatista.finanzas.data.local.Transaccion
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class Tono { BUENO, NEUTRO, ALERTA }

data class Consejo(val tema: String, val texto: String, val tono: Tono)

/** Consejos sacados de tus datos, con reglas y sin IA. Cada uno solo aparece si hay datos que lo respalden. */
object Consejos {
    const val A_LA_VEZ = 3
    private const val HORMIGA = 300_00L
    private val ES = Locale.forLanguageTag("es")

    private fun rd(c: Long) = pesosEnteros(c)
    private fun fecha(t: Transaccion): LocalDate = LocalDate.parse(t.fecha)
    private fun meses(n: Int) = if (n == 1) "1 mes" else "$n meses"

    /** Todos los que aplican hoy, intercalados por tema para que no salgan dos parecidos seguidos. */
    fun todos(f: Foto, hoy: LocalDate): List<Consejo> {
        val porTema = (ritmo(f, hoy) + habitos(f, hoy) + comparaciones(f, hoy) + topes(f, hoy) + suscripciones(f, hoy) + tarjetaYMetas(f, hoy))
            .groupBy { it.tema }.values.toList()
        val mayor = porTema.maxOfOrNull { it.size } ?: 0
        return (0 until mayor).flatMap { i -> porTema.mapNotNull { it.getOrNull(i) } }
    }

    /** Los que tocan hoy; cada [vuelta] ("Otros consejos") pasa a los siguientes hasta agotarlos. */
    fun elegir(todos: List<Consejo>, hoy: LocalDate, vuelta: Int = 0): List<Consejo> {
        if (todos.size <= A_LA_VEZ) return todos
        val inicio = Math.floorMod((hoy.toEpochDay() + vuelta) * A_LA_VEZ, todos.size.toLong()).toInt()
        return (0 until A_LA_VEZ).map { todos[(inicio + it) % todos.size] }
    }

    private fun gastos(f: Foto) = f.transacciones.filter { Calculos.cuenta(it) && Calculos.esGasto(it) }

    /** Las últimas quincenas cerradas con algún gasto, de la más nueva a la más vieja. */
    private fun cerradas(f: Foto, hoy: LocalDate, n: Int = 3): List<Quincena> {
        val g = gastos(f)
        return generateSequence(Quincena.de(hoy).anterior()) { it.anterior() }.take(n)
            .filter { q -> g.any { q.contiene(fecha(it)) } }.toList()
    }

    private fun ritmo(f: Foto, hoy: LocalDate): List<Consejo> {
        val l = mutableListOf<Consejo>()
        val q = Quincena.de(hoy)
        val r = f.resumen(hoy, q)
        val rt = Analisis.ritmo(q, hoy, r.gastado, r.ingreso + r.ingresosExtra - r.apartado)
        if (rt.gastable > 0L && rt.diasTranscurridos in 3 until rt.diasTotales) {
            val dif = rt.proyeccion - rt.gastable
            l += if (dif > 0L) Consejo("ritmo", "A este ritmo te pasarás por ${rd(dif)} antes del cobro.", Tono.ALERTA)
            else Consejo("ritmo", "A este ritmo llegas al cobro con ${rd(-dif)} de sobra.", Tono.BUENO)
        }
        val lim = f.limite(hoy)
        if (lim.activo && lim.alcancia >= 100_00L) {
            l += Consejo("ritmo", "Ya guardaste ${rd(lim.alcancia)} por no gastar todo tu límite.", Tono.BUENO)
        }
        r.categorias.filter { it.nivel == Nivel.AVISO }.forEach { e ->
            val queda = (e.categoria.topeCentavos ?: 0L) - e.gastadoCentavos
            if (queda > 0L && rt.diasRestantes > 1) {
                l += Consejo("ritmo", "En ${e.categoria.nombre} te quedan ${rd(queda)} para ${rt.diasRestantes} días: ${rd(queda / rt.diasRestantes)} por día.", Tono.NEUTRO)
            }
        }
        return l
    }

    private fun habitos(f: Foto, hoy: LocalDate): List<Consejo> {
        val l = mutableListOf<Consejo>()
        val tasa = f.presupuesto.tasaUsdDop
        fun monto(t: Transaccion): Long = Calculos.enPesosDop(t, tasa)
        fun suma(ts: List<Transaccion>): Long = ts.sumOf { monto(it) }
        val g = gastos(f).filter { !it.id.startsWith("pago-") && !fecha(it).isAfter(hoy) }
        val mes = g.filter { fecha(it).isAfter(hoy.minusDays(30)) }

        val chicos = mes.filter { monto(it) < HORMIGA }
        if (chicos.size >= 5) {
            l += Consejo("habitos", "Hiciste ${chicos.size} gastos de menos de ${rd(HORMIGA)} en 30 días. Juntos suman ${rd(suma(chicos))}.", Tono.NEUTRO)
        }
        mes.filter { it.comercio.isNotBlank() }.groupBy { Analisis.claveComercio(it.comercio) }.values
            .filter { it.size >= 6 }.maxByOrNull { suma(it) }?.let { v ->
                l += Consejo("habitos", "Fuiste ${v.size} veces a ${nombreComercio(v.first().comercio)} en 30 días. Una menos por semana te ahorra unos ${rd(suma(v) / v.size * 4)} al mes.", Tono.NEUTRO)
            }

        val recientes = g.filter { fecha(it).isAfter(hoy.minusDays(60)) }
        val primero = recientes.minOfOrNull { it.fecha }?.let { LocalDate.parse(it) }
        if (primero != null && recientes.size >= 10 && ChronoUnit.DAYS.between(primero, hoy) >= 20) {
            val dias = generateSequence(primero) { it.plusDays(1) }.takeWhile { !it.isAfter(hoy) }.toList()
            fun finde(d: LocalDate) = d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY
            val fin = suma(recientes.filter { finde(fecha(it)) }) / maxOf(dias.count { finde(it) }, 1)
            val semana = suma(recientes.filter { !finde(fecha(it)) }) / maxOf(dias.count { !finde(it) }, 1)
            if (semana > 0L && fin * 10 >= semana * 14) {
                l += Consejo("habitos", "Un día de fin de semana te cuesta ${rd(fin)}; uno entre semana, ${rd(semana)}.", Tono.NEUTRO)
            }
            val total = suma(recientes)
            val (dia, gastado) = recientes.groupBy { fecha(it).dayOfWeek }.mapValues { (_, v) -> suma(v) }.maxBy { it.value }
            if (total > 0L && gastado * 100 / total >= 28) {
                l += Consejo("habitos", "El ${dia.getDisplayName(TextStyle.FULL, ES)} se lleva el ${gastado * 100 / total} % de lo que gastas.", Tono.NEUTRO)
            }
        }
        val qs = cerradas(f, hoy)
        if (qs.size >= 2) {
            val total = qs.sumOf { q -> suma(g.filter { q.contiene(fecha(it)) }) }
            val alCobrar = qs.sumOf { q -> suma(g.filter { q.contiene(fecha(it)) && fecha(it).isBefore(q.inicio.plusDays(3)) }) }
            if (total > 0L && alCobrar * 100 / total >= 40) {
                l += Consejo("habitos", "En los 3 días después de cobrar se te va el ${alCobrar * 100 / total} % de la quincena.", Tono.ALERTA)
            }
        }
        val sinGastar = g.maxOfOrNull { it.fecha }?.let { ChronoUnit.DAYS.between(LocalDate.parse(it), hoy) - 1 } ?: 0L
        if (sinGastar in 2L..14L) l += Consejo("habitos", "Llevas $sinGastar días sin gastar. Sigue así.", Tono.BUENO)
        return l
    }

    private fun comparaciones(f: Foto, hoy: LocalDate): List<Consejo> {
        val l = mutableListOf<Consejo>()
        val q = Quincena.de(hoy)
        val tasa = f.presupuesto.tasaUsdDop
        Analisis.comparacion(f.categorias, f.transacciones, q, tasa)
            .firstOrNull { it.anterior > 0L && it.diferencia > 0L && it.diferencia * 4 >= it.anterior }?.let {
                l += Consejo("comparacion", "Ya gastaste en ${it.categoria.nombre} ${rd(it.diferencia)} más que en toda la quincena pasada.", Tono.ALERTA)
            }
        val n = ChronoUnit.DAYS.between(q.inicio, hoy)
        val qs = cerradas(f, hoy)
        if (qs.size >= 2 && n >= 3L) {
            fun hasta(x: Quincena): Long = Analisis.porDia(f.transacciones, x, tasa).filterKeys { !it.isAfter(x.inicio.plusDays(n)) }.values.sum()
            val ahora = hasta(q)
            val normal = qs.sumOf { hasta(it) } / qs.size
            if (normal > 0L && ahora * 100 >= normal * 115) {
                l += Consejo("comparacion", "Llevas ${rd(ahora)} gastados. A esta altura sueles llevar ${rd(normal)}.", Tono.ALERTA)
            } else if (normal > 0L && ahora * 100 <= normal * 85) {
                l += Consejo("comparacion", "Llevas ${rd(normal - ahora)} menos que de costumbre a esta altura.", Tono.BUENO)
            }
        }
        if (f.hayIngresos) {
            val racha = qs.takeWhile { f.resumen(hoy, it).disponible >= 0L }.size
            if (racha >= 2) l += Consejo("comparacion", "Cerraste $racha quincenas seguidas sin pasarte.", Tono.BUENO)
        }
        return l
    }

    private fun topes(f: Foto, hoy: LocalDate): List<Consejo> {
        val qs = cerradas(f, hoy)
        if (qs.size < 2) return emptyList()
        val porQ = qs.map { Calculos.gastoPorCategoria(f.transacciones, it, f.presupuesto.tasaUsdDop) }
        return f.categorias.mapNotNull { c ->
            val tope = c.topeCentavos?.takeIf { it > 0L } ?: return@mapNotNull null
            val g = porQ.map { maxOf(it[c.id] ?: 0L, 0L) }
            val media = g.sum() / g.size
            when {
                g.all { it > tope } ->
                    Consejo("topes", "Siempre pasas el tope de ${c.nombre}: gastas unos ${rd(media)}. Recorta o pon un tope que puedas cumplir.", Tono.ALERTA)
                g.all { it in 1L..(tope / 2) } ->
                    Consejo("topes", "En ${c.nombre} te sobra más de la mitad del tope. Bájalo y manda ${rd(tope - media)} al ahorro.", Tono.BUENO)
                else -> null
            }
        }
    }

    private fun suscripciones(f: Foto, hoy: LocalDate): List<Consejo> {
        val rs = Analisis.recurrentes(f.transacciones, f.presupuesto.tasaUsdDop, hoy)
        val l = mutableListOf<Consejo>()
        if (rs.isNotEmpty()) {
            l += Consejo("suscripciones", "Tus cargos que se repiten suman ${rd(rs.sumOf { it.montoTipico } * 12)} al año. ¿Los usas todos?", Tono.NEUTRO)
        }
        rs.filter { !it.proxima.isAfter(hoy.plusDays(3)) }.forEach {
            l += Consejo("suscripciones", "${nombreComercio(it.comercio)} te cobrará unos ${rd(it.montoTipico)} el ${it.proxima.dayOfMonth}.", Tono.NEUTRO)
        }
        return l
    }

    private fun tarjetaYMetas(f: Foto, hoy: LocalDate): List<Consejo> {
        val l = mutableListOf<Consejo>()
        val p = f.presupuesto
        fun plazo(monto: Long, alMes: Long) = ((monto + alMes - 1) / alMes).toInt()
        val deuda = Calculos.tarjeta(f.cortes, f.transacciones, p).balanceEstimado ?: 0L
        if (deuda > 0L && p.pagoTarjetaMensual > 0L) {
            val antes = plazo(deuda, p.pagoTarjetaMensual) - plazo(deuda, p.pagoTarjetaMensual + 1_000_00L)
            if (antes > 0) l += Consejo("tarjeta", "Con ${rd(1_000_00L)} más al mes terminas la tarjeta ${meses(antes)} antes, sin contar intereses.", Tono.NEUTRO)
        }
        // Solo metas tuyas: sin ninguna, Calculos.metas devuelve una de ejemplo
        Calculos.metas(f.metas, f.aportes, p, hoy).filter { e -> f.metas.any { it.id == e.meta.id } }.firstOrNull { it.ahorrado < it.meta.metaCentavos && it.meta.aporteMensualCentavos > 0L }?.let { e ->
            val falta = e.meta.metaCentavos - e.ahorrado
            val antes = plazo(falta, e.meta.aporteMensualCentavos) - plazo(falta, e.meta.aporteMensualCentavos + 500_00L)
            if (antes > 0) l += Consejo("metas", "Con ${rd(500_00L)} más al mes llegas a ${e.meta.nombre} ${meses(antes)} antes.", Tono.NEUTRO)
        }
        val extra = Calculos.ingresosExtra(f.transacciones, Quincena.de(hoy), p.tasaUsdDop)
        if (extra > 0L) {
            val destino = if (deuda > 0L) "la tarjeta" else "tu ahorro"
            l += Consejo("metas", "Te entraron ${rd(extra)} extra. Mándalos a $destino antes de que se gasten.", Tono.NEUTRO)
        }
        return l
    }
}
