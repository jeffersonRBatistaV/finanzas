package com.jeffersonbatista.finanzas.dominio

import com.jeffersonbatista.finanzas.data.local.AporteAhorro
import com.jeffersonbatista.finanzas.data.local.Categoria
import com.jeffersonbatista.finanzas.data.local.CorteTarjeta
import com.jeffersonbatista.finanzas.data.local.META_EMERGENCIA
import com.jeffersonbatista.finanzas.data.local.Meta
import com.jeffersonbatista.finanzas.data.local.Transaccion
import java.time.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlin.math.ceil
import kotlin.math.roundToLong

/** Configuración del presupuesto (claves iguales a las del servidor). */
data class Presupuesto(
    val ingreso15: Long = 0,
    val ingreso30: Long = 0,
    val pagoTarjetaMensual: Long = 12_000_00,
    val metaAhorro: Long = 20_000_00,
    val aporteAhorroMensual: Long = 2_750_00,
    val tasaUsdDop: Double = 62.0,
    /** Si está activo, lo que sobra del tope de una categoría se suma al tope de la quincena siguiente. */
    val arrastre: Boolean = false,
    /** Interés anual de la tarjeta, en %. 0 si no se sabe. */
    val tasaTarjetaAnual: Double = 0.0,
    /** Balance de la tarjeta que escribiste según el banco; desde ahí se suman consumos y se restan pagos. */
    val balanceTarjeta: BalanceTarjeta? = null,
) {
    companion object {
        val CLAVES = mapOf(
            "ingreso_quincena_15" to "Ingreso del día 15",
            "ingreso_quincena_30" to "Ingreso del día 30",
            "pago_tarjeta_mensual" to "Pago mensual a la tarjeta",
            "tasa_usd_dop" to "Pesos por cada dólar",
        )

        fun desde(config: Map<String, String>): Presupuesto {
            fun c(k: String, def: Long) = config[k]?.toDoubleOrNull()?.let { (it * 100).roundToLong() } ?: def
            val d = Presupuesto()
            return Presupuesto(
                ingreso15 = c("ingreso_quincena_15", d.ingreso15),
                ingreso30 = c("ingreso_quincena_30", d.ingreso30),
                pagoTarjetaMensual = c("pago_tarjeta_mensual", d.pagoTarjetaMensual),
                metaAhorro = c("meta_ahorro", d.metaAhorro),
                aporteAhorroMensual = c("aporte_ahorro_mensual", d.aporteAhorroMensual),
                tasaUsdDop = config["tasa_usd_dop"]?.toDoubleOrNull() ?: d.tasaUsdDop,
                arrastre = config["arrastre_sobrantes"] == "1",
                tasaTarjetaAnual = config["tasa_tarjeta_anual"]?.toDoubleOrNull() ?: 0.0,
                balanceTarjeta = BalanceTarjeta.leer(config[BalanceTarjeta.CLAVE]),
            )
        }
    }
}

/** Balance real de la tarjeta en una fecha. Los movimientos de ese mismo día que ya estaban van en [incluidos]. */
@Serializable
data class BalanceTarjeta(
    @SerialName("monto_centavos") val montoCentavos: Long,
    val fecha: String,
    val incluidos: List<String> = emptyList(),
) {
    /** Movimiento posterior al ajuste: todavía no está en [montoCentavos]. */
    fun falta(t: Transaccion) = t.fecha > fecha || (t.fecha == fecha && t.id !in incluidos)

    fun escribir(): String = JSON.encodeToString(this)

    companion object {
        const val CLAVE = "balance_tarjeta"
        private val JSON = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

        fun leer(texto: String?): BalanceTarjeta? =
            if (texto.isNullOrBlank()) null
            else runCatching { JSON.decodeFromString<BalanceTarjeta>(texto).also { LocalDate.parse(it.fecha) } }.getOrNull()

        fun nuevo(montoCentavos: Long, hoy: LocalDate, txs: List<Transaccion>) =
            BalanceTarjeta(montoCentavos, hoy.toString(), txs.filter { it.fecha == hoy.toString() && Calculos.mueveTarjeta(it) }.map { it.id })
    }
}

enum class Nivel { OK, AVISO, EXCEDIDO }

data class EstadoCategoria(
    val categoria: Categoria,
    val gastadoCentavos: Long,
    val porcentaje: Double?,
    val nivel: Nivel,
)

data class EstadoTarjeta(
    val balanceCorte: Long?,
    val fechaLimite: LocalDate?,
    val pagadoDesdeCorte: Long,
    val balanceEstimado: Long?,
    val mesesRestantes: Int?,
    val consumidoDesdeCorte: Long = 0,
    /** Día en que escribiste el balance del banco; null si se parte del aviso de corte. */
    val ajustado: LocalDate? = null,
)

data class EstadoAhorro(
    val ahorrado: Long,
    val meta: Long,
    val porcentaje: Double,
    val mesesRestantes: Int?,
    val fechaEstimada: LocalDate?,
)

data class EstadoMeta(
    val meta: Meta,
    val ahorrado: Long,
    val porcentaje: Double,
    val mesesRestantes: Int?,
    val fechaEstimada: LocalDate?,
)

data class ResumenPanel(
    val quincena: Quincena,
    val ingreso: Long,
    val apartado: Long,
    val gastado: Long,
    val disponible: Long,
    val categorias: List<EstadoCategoria>,
    val tarjeta: EstadoTarjeta,
    val ahorro: EstadoAhorro,
    val sinCategoria: Int,
    /** Dinero que entró en la quincena fuera del salario (depósitos, transferencias, ventas). */
    val ingresosExtra: Long = 0,
)

object Calculos {
    const val UMBRAL_AVISO = 0.8
    const val DIAS_CORTE_A_LIMITE = 20L
    /** El aviso del banco llega unos 3 días antes del límite y ya descuenta los pagos hechos hasta entonces. */
    const val DIAS_AVISO_A_LIMITE = 3L
    /** Antes de esta fecha los consumos con crédito no contaban: así no cambian las quincenas ya cerradas. */
    const val CREDITO_CUENTA_DESDE = "2026-12-28"

    fun enPesosDop(t: Transaccion, tasa: Double): Long =
        if (t.moneda == "USD") (t.montoCentavos * tasa).roundToLong() else t.montoCentavos

    /** Gasto con cualquier medio de pago: también la tarjeta de crédito. */
    fun esGasto(t: Transaccion) = t.tipo == "gasto" || (t.tipo == "consumo_credito" && t.fecha >= CREDITO_CUENTA_DESDE)

    /** Cuenta para topes: gastos y reembolsos vivos que no son duplicados. */
    fun cuenta(t: Transaccion) = !t.borrado && t.duplicadoDe == null && (esGasto(t) || t.tipo == "reembolso")

    /** Sube o baja lo que debes en la tarjeta. */
    fun mueveTarjeta(t: Transaccion) = !t.borrado && (t.tipo == "consumo_credito" || t.tipo == "pago_tarjeta")

    /** Gasto que la app no supo clasificar y que nadie ha revisado. */
    fun porClasificar(t: Transaccion) =
        cuenta(t) && esGasto(t) && t.categoriaId == CATEGORIA_POR_DEFECTO && !t.categoriaManual

    private val JSON_PARTES = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

    fun leerPartes(t: Transaccion): List<com.jeffersonbatista.finanzas.data.local.Parte> =
        if (t.partes.isBlank()) emptyList()
        else runCatching { JSON_PARTES.decodeFromString<List<com.jeffersonbatista.finanzas.data.local.Parte>>(t.partes) }.getOrDefault(emptyList())

    fun escribirPartes(partes: List<com.jeffersonbatista.finanzas.data.local.Parte>): String =
        if (partes.isEmpty()) "" else JSON_PARTES.encodeToString(partes)

    /** (categoría, monto en la moneda del movimiento). Igual que en el servidor: partes inválidas = todo a la principal. */
    fun repartir(t: Transaccion): List<Pair<String, Long>> {
        val principal = t.categoriaId ?: CATEGORIA_POR_DEFECTO
        val partes = leerPartes(t)
        val asignado = partes.sumOf { it.montoCentavos }
        if (partes.isEmpty() || partes.any { it.montoCentavos <= 0 } || asignado > t.montoCentavos) {
            return listOf(principal to t.montoCentavos)
        }
        val resto = t.montoCentavos - asignado
        return (if (resto > 0) listOf(principal to resto) else emptyList()) + partes.map { it.categoriaId to it.montoCentavos }
    }

    /** Monto en pesos que un movimiento aporta a cada categoría. */
    fun porCategoria(t: Transaccion, tasa: Double): List<Pair<String, Long>> =
        repartir(t).map { (c, m) -> c to enPesosDop(t.copy(montoCentavos = m), tasa) }

    fun gastoPorCategoria(txs: List<Transaccion>, q: Quincena, tasa: Double): Map<String, Long> =
        txs.filter { cuenta(it) && q.contiene(LocalDate.parse(it.fecha)) }
            .flatMap { t -> porCategoria(t, tasa).map { (c, m) -> c to (if (t.tipo == "reembolso") -m else m) } }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, l) -> l.sum() }

    fun ingresosExtra(txs: List<Transaccion>, q: Quincena, tasa: Double): Long =
        txs.filter { !it.borrado && it.tipo == "ingreso" && q.contiene(LocalDate.parse(it.fecha)) }.sumOf { enPesosDop(it, tasa) }

    fun nivel(gastado: Long, tope: Long?): Pair<Double?, Nivel> {
        if (tope == null || tope <= 0) return null to Nivel.OK
        val p = gastado.toDouble() / tope
        return (p * 100) to when {
            p > 1 -> Nivel.EXCEDIDO
            p >= UMBRAL_AVISO -> Nivel.AVISO
            else -> Nivel.OK
        }
    }

    /** Suma al tope de cada categoría lo que sobró en la quincena anterior (solo la anterior, sin acumular más atrás). */
    fun conArrastre(cats: List<Categoria>, txs: List<Transaccion>, q: Quincena, tasa: Double): List<Categoria> {
        val previo = gastoPorCategoria(txs, q.anterior(), tasa)
        return cats.map { c ->
            val tope = c.topeCentavos ?: return@map c
            c.copy(topeCentavos = tope + maxOf(tope - maxOf(previo[c.id] ?: 0, 0), 0))
        }
    }

    fun estadoCategorias(
        cats: List<Categoria>, txs: List<Transaccion>, q: Quincena, tasa: Double, arrastre: Boolean = false,
    ): List<EstadoCategoria> {
        val totales = gastoPorCategoria(txs, q, tasa)
        val base = if (arrastre) conArrastre(cats, txs, q, tasa) else cats
        return base.filter { !it.borrado }.sortedBy { it.orden }.map { c ->
            val g = maxOf(totales[c.id] ?: 0, 0)
            val (p, n) = nivel(g, c.topeCentavos)
            EstadoCategoria(c, g, p, n)
        }
    }

    /**
     * Lo que debes hoy: el balance que escribiste (o, si no hay, el del último aviso de corte),
     * más los consumos y menos los pagos que ese balance todavía no incluye.
     */
    fun tarjeta(cortes: List<CorteTarjeta>, txs: List<Transaccion>, p: Presupuesto): EstadoTarjeta {
        val corte = cortes.filter { !it.borrado }.maxByOrNull { it.fechaLimite }
        val limite = corte?.let { LocalDate.parse(it.fechaLimite) }
        val ajuste = p.balanceTarjeta
        val base = ajuste?.montoCentavos ?: corte?.balanceCentavos ?: return EstadoTarjeta(null, null, 0, null, null)
        fun suma(tipo: String, dias: Long) = txs.filter {
            mueveTarjeta(it) && it.tipo == tipo &&
                (ajuste?.falta(it) ?: !LocalDate.parse(it.fecha).isBefore(limite!!.minusDays(dias)))
        }.sumOf { enPesosDop(it, p.tasaUsdDop) }
        val pagado = suma("pago_tarjeta", DIAS_AVISO_A_LIMITE)
        val consumido = suma("consumo_credito", DIAS_CORTE_A_LIMITE)
        val balance = maxOf(base + consumido - pagado, 0)
        val meses = if (p.pagoTarjetaMensual > 0) ceil(balance.toDouble() / p.pagoTarjetaMensual).toInt() else null
        return EstadoTarjeta(base, limite, pagado, balance, meses, consumido, ajuste?.let { LocalDate.parse(it.fecha) })
    }

    fun ahorro(aportes: List<AporteAhorro>, p: Presupuesto, hoy: LocalDate): EstadoAhorro {
        val ahorrado = aportes.filter { !it.borrado && it.metaId == META_EMERGENCIA }.sumOf { it.montoCentavos }
        val falta = maxOf(p.metaAhorro - ahorrado, 0)
        val meses = if (p.aporteAhorroMensual > 0) ceil(falta.toDouble() / p.aporteAhorroMensual).toInt() else null
        val porcentaje = if (p.metaAhorro > 0) minOf(ahorrado.toDouble() / p.metaAhorro, 1.0) * 100 else 100.0
        return EstadoAhorro(ahorrado, p.metaAhorro, porcentaje, meses, meses?.let { hoy.plusMonths(it.toLong()) })
    }

    /** Estado de cada meta. Sin metas sincronizadas aún, se muestra el fondo de emergencia del presupuesto. */
    fun metas(metas: List<Meta>, aportes: List<AporteAhorro>, p: Presupuesto, hoy: LocalDate): List<EstadoMeta> {
        val lista = metas.filter { !it.borrado }.sortedWith(compareBy({ it.orden }, { it.nombre }))
            .ifEmpty { listOf(Meta(META_EMERGENCIA, "Fondo de emergencia", p.metaAhorro, p.aporteAhorroMensual)) }
        return lista.map { m ->
            val ahorrado = aportes.filter { !it.borrado && it.metaId == m.id }.sumOf { it.montoCentavos }
            val falta = maxOf(m.metaCentavos - ahorrado, 0)
            val meses = if (m.aporteMensualCentavos > 0) ceil(falta.toDouble() / m.aporteMensualCentavos).toInt() else null
            val pct = if (m.metaCentavos > 0) minOf(ahorrado.toDouble() / m.metaCentavos, 1.0) * 100 else 100.0
            EstadoMeta(m, ahorrado, pct, if (falta == 0L) 0 else meses, meses?.let { hoy.plusMonths(it.toLong()) })
        }
    }

    fun resumen(
        hoy: LocalDate,
        cats: List<Categoria>,
        txs: List<Transaccion>,
        cortes: List<CorteTarjeta>,
        aportes: List<AporteAhorro>,
        p: Presupuesto,
        quincena: Quincena = Quincena.de(hoy),
        /** Lo que ya tiene dueño: ahorro, tarjeta y pagos que aún no son un gasto (ver [Compromisos]). */
        apartado: Long = 0,
    ): ResumenPanel {
        val estados = estadoCategorias(cats, txs, quincena, p.tasaUsdDop, p.arrastre)
        val gastado = estados.sumOf { it.gastadoCentavos }
        val ingreso = if (quincena.diaCobro == 15) p.ingreso15 else p.ingreso30
        val sinCategoria = txs.count { porClasificar(it) && quincena.contiene(LocalDate.parse(it.fecha)) }
        val extra = ingresosExtra(txs, quincena, p.tasaUsdDop)
        return ResumenPanel(
            quincena, ingreso, apartado, gastado, ingreso + extra - apartado - gastado, estados,
            tarjeta(cortes, txs, p), ahorro(aportes, p, hoy), sinCategoria, extra,
        )
    }
}
