package com.jeffersonbatista.finanzas.dominio

import com.jeffersonbatista.finanzas.data.local.AporteAhorro
import com.jeffersonbatista.finanzas.data.local.CorteTarjeta
import com.jeffersonbatista.finanzas.data.local.Meta
import com.jeffersonbatista.finanzas.data.local.Transaccion
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** Categoría donde se anotan los pagos fijos confirmados. Sin tope: no debe disparar alertas. */
const val CATEGORIA_PAGOS_FIJOS = "pagos_fijos"

/** Pago que se repite cada mes (internet, alquiler…). Se guarda como una fila de `config`. */
@Serializable
data class PagoFijo(
    val id: String,
    val nombre: String,
    @SerialName("monto_centavos") val montoCentavos: Long,
    /** Día del mes; si el mes es más corto, el último. */
    val dia: Int,
    /** Cómo aparece en los correos del banco, para marcarlo pagado sin preguntar. */
    val comercio: String = "",
    val activo: Boolean = true,
)

object PagosFijos {
    const val PREFIJO = "pago_fijo:"
    private val JSON = Json { ignoreUnknownKeys = true }
    private val DE_FABRICA = listOf(PagoFijo("internet", "Internet", 1_500_00L, 4))

    fun leer(texto: String): PagoFijo? = runCatching { JSON.decodeFromString(PagoFijo.serializer(), texto) }.getOrNull()

    fun escribir(p: PagoFijo): String = JSON.encodeToString(PagoFijo.serializer(), p)

    /** Los de fábrica más los guardados; los guardados mandan (así se pueden editar o quitar). */
    fun desde(config: Map<String, String>): List<PagoFijo> {
        val guardados = config.filterKeys { it.startsWith(PREFIJO) }.values.mapNotNull(::leer).associateBy { it.id }
        return (DE_FABRICA.associateBy { it.id } + guardados).values
            .filter { it.activo && it.montoCentavos > 0 }
            .sortedWith(compareBy({ it.dia }, { it.nombre }))
    }
}

/** Lo que respondiste cuando la app preguntó por un compromiso. */
@Serializable
data class RespuestaCompromiso(
    val pospuesto: Int = 0,
    /** Último día en que se preguntó (AAAA-MM-DD). */
    val preguntado: String = "",
    val razon: String = "",
)

enum class TipoCompromiso { AHORRO, TARJETA, PAGO_FIJO, SUSCRIPCION }

/** Dinero de la quincena que ya tiene dueño: no se puede gastar. */
data class Compromiso(
    val clave: String,
    val tipo: TipoCompromiso,
    val titulo: String,
    /** Total reservado en la quincena, esté o no pagado. */
    val monto: Long,
    /** Lo que todavía falta por pagar o mover. */
    val falta: Long,
    val vence: LocalDate,
    /** Id del gasto que lo pagó; ese gasto no consume el límite diario (ya estaba reservado). */
    val gastoId: String? = null,
    /** Solo ahorro: cuánto falta en cada meta. */
    val metas: List<Pair<String, Long>> = emptyList(),
    val pago: PagoFijo? = null,
) {
    val hecho: Boolean get() = falta <= 0L

    /** Lo que se resta de lo disponible; si ya es un gasto anotado, se resta como gasto y no otra vez aquí. */
    val apartado: Long get() = if (gastoId != null) 0L else monto
}

object Compromisos {
    const val PREFIJO_RESPUESTA = "compromiso:"

    /** "1": al cobrar, el ahorro de las metas se anota solo, sin preguntar. */
    const val AHORRO_AUTOMATICO = "ahorro_auto_confirmar"
    const val MAX_POSPONER = 2
    const val RAZON_MINIMA = 10
    private const val DIA_TARJETA = 24
    private const val DIAS_AVISO_TARJETA = 4L
    private const val DIAS_ATRASO = 10L
    private const val DIAS_BANCO_TARDE = 5L
    private val JSON = Json { ignoreUnknownKeys = true }

    fun leerRespuesta(config: Map<String, String>, clave: String): RespuestaCompromiso =
        config[PREFIJO_RESPUESTA + clave]
            ?.let { runCatching { JSON.decodeFromString(RespuestaCompromiso.serializer(), it) }.getOrNull() }
            ?: RespuestaCompromiso()

    fun escribirRespuesta(r: RespuestaCompromiso): String = JSON.encodeToString(RespuestaCompromiso.serializer(), r)

    fun idPago(p: PagoFijo, vence: LocalDate) = "pago-${p.id}-${YearMonth.from(vence)}"

    /** La fecha en que cae el día [dia] del mes dentro de la quincena, si cae. */
    fun fechaEn(q: Quincena, dia: Int): LocalDate? =
        listOf(YearMonth.from(q.inicio), YearMonth.from(q.fin)).distinct()
            .map { it.atDay(minOf(dia, it.lengthOfMonth())) }
            .firstOrNull { q.contiene(it) }

    /** Pagos del sobrante de la quincena pasada: no cuentan como el pago de esta. */
    private fun esCierre(id: String) = id.startsWith("cierre-")

    fun de(
        q: Quincena,
        hoy: LocalDate,
        txs: List<Transaccion>,
        metas: List<Meta>,
        aportes: List<AporteAhorro>,
        cortes: List<CorteTarjeta>,
        p: Presupuesto,
        pagos: List<PagoFijo>,
    ): List<Compromiso> {
        val fijos = pagos.mapNotNull { pagoFijo(it, q, txs, p.tasaUsdDop) }
        return listOfNotNull(ahorro(q, hoy, metas, aportes, p), tarjeta(q, txs, cortes, p)) +
            fijos + suscripciones(q, hoy, txs, p.tasaUsdDop, pagos, fijos.mapNotNull { it.gastoId }.toSet())
    }

    private fun ahorro(q: Quincena, hoy: LocalDate, metas: List<Meta>, aportes: List<AporteAhorro>, p: Presupuesto): Compromiso? {
        var reservado = 0L
        val faltan = mutableListOf<Pair<String, Long>>()
        for (e in Calculos.metas(metas, aportes, p, hoy)) {
            val m = e.meta
            val suyos = aportes.filter { !it.borrado && it.metaId == m.id }
            val aportado = suyos.filter { !esCierre(it.id) && q.contiene(LocalDate.parse(it.fecha)) }.sumOf { it.montoCentavos }
            // El aporte automático viejo cubría el mes entero: también la quincena del 30
            val cubierto = q.diaCobro == 30 &&
                suyos.any { it.id.startsWith("auto-") && q.anterior().contiene(LocalDate.parse(it.fecha)) }
            val faltaMeta = maxOf(m.metaCentavos - (e.ahorrado - aportado), 0L)
            val objetivo = if (cubierto) 0L else minOf(m.aporteMensualCentavos / 2, faltaMeta)
            reservado += maxOf(objetivo, aportado)
            if (objetivo > aportado) faltan += m.id to (objetivo - aportado)
        }
        if (reservado <= 0L) return null
        return Compromiso("ahorro-${q.inicio}", TipoCompromiso.AHORRO, "Ahorro", reservado, faltan.sumOf { it.second }, q.inicio, metas = faltan)
    }

    private fun tarjeta(q: Quincena, txs: List<Transaccion>, cortes: List<CorteTarjeta>, p: Presupuesto): Compromiso? {
        val pagado = txs.filter { !it.borrado && it.tipo == "pago_tarjeta" && !esCierre(it.id) && q.contiene(LocalDate.parse(it.fecha)) }
            .sumOf { Calculos.enPesosDop(it, p.tasaUsdDop) }
        val estado = Calculos.tarjeta(cortes, txs, p)
        val limite = estado.fechaLimite
        val vence = limite?.takeIf { q.contiene(it) } ?: fechaEn(q, limite?.dayOfMonth ?: DIA_TARJETA)
        val balance = estado.balanceEstimado
        val objetivo: Long = when {
            vence == null -> 0L
            balance == null -> p.pagoTarjetaMensual
            else -> minOf(p.pagoTarjetaMensual, balance + pagado)
        }
        val reservado = maxOf(objetivo, pagado)
        if (reservado <= 0L) return null
        return Compromiso(
            "tarjeta-${q.inicio}", TipoCompromiso.TARJETA, "Tarjeta de crédito", reservado, maxOf(objetivo - pagado, 0L), vence ?: q.fin,
        )
    }

    private fun parecidoMonto(a: Long, b: Long) = abs(a - b) <= b * 0.15

    private fun nombresParecidos(comercio: String, alias: String, nombre: String): Boolean {
        fun c(id: String, com: String, al: String) = Candidato(id, 0L, "DOP", LocalDate.of(2000, 1, 1), com, al, "")
        return nombre.isNotBlank() && Duplicados.comerciosParecidos(c("a", comercio, alias), c("b", nombre, ""))
    }

    private fun pagoFijo(pf: PagoFijo, q: Quincena, txs: List<Transaccion>, tasa: Double): Compromiso? {
        val vence = fechaEn(q, pf.dia) ?: return null
        val id = idPago(pf, vence)
        val anotado = txs.firstOrNull { !it.borrado && it.id == id }
        val delBanco = txs.firstOrNull {
            Calculos.cuenta(it) && Calculos.esGasto(it) && it.fuente != "manual" &&
                ChronoUnit.DAYS.between(vence, LocalDate.parse(it.fecha)) in -7L..DIAS_ATRASO &&
                parecidoMonto(Calculos.enPesosDop(it, tasa), pf.montoCentavos) &&
                nombresParecidos(it.comercio, it.alias, pf.comercio.ifBlank { pf.nombre })
        }
        val pagadoCon = delBanco ?: anotado
        val monto = pagadoCon?.let { Calculos.enPesosDop(it, tasa) } ?: pf.montoCentavos
        return Compromiso(
            id, TipoCompromiso.PAGO_FIJO, pf.nombre, monto, if (pagadoCon == null) monto else 0L, vence,
            gastoId = pagadoCon?.let { it.duplicadoDe ?: it.id }, pago = pf,
        )
    }

    private fun suscripciones(
        q: Quincena, hoy: LocalDate, txs: List<Transaccion>, tasa: Double, pagos: List<PagoFijo>, yaLigados: Set<String>,
    ): List<Compromiso> = Analisis.recurrentes(txs, tasa, hoy).mapNotNull { rc ->
        val clave = Analisis.claveComercio(rc.comercio)
        if (pagos.any { nombresParecidos(rc.comercio, "", it.comercio.ifBlank { it.nombre }) }) return@mapNotNull null
        val cobrado = txs.filter {
            Calculos.cuenta(it) && Calculos.esGasto(it) && Analisis.claveComercio(it.comercio) == clave &&
                q.contiene(LocalDate.parse(it.fecha)) && parecidoMonto(Calculos.enPesosDop(it, tasa), rc.montoTipico)
        }.maxByOrNull { it.fecha }
        when {
            cobrado != null && cobrado.id in yaLigados -> null
            cobrado != null -> Compromiso(
                "sus-$clave-${q.inicio}", TipoCompromiso.SUSCRIPCION, rc.comercio, Calculos.enPesosDop(cobrado, tasa), 0L,
                LocalDate.parse(cobrado.fecha), gastoId = cobrado.id,
            )
            q.contiene(rc.proxima) ->
                Compromiso("sus-$clave-${q.inicio}", TipoCompromiso.SUSCRIPCION, rc.comercio, rc.montoTipico, rc.montoTipico, rc.proxima)
            else -> null
        }
    }

    /**
     * Lo que la app debe preguntar hoy, en orden. El ahorro insiste en cada apertura hasta que lo
     * confirmes o digas por qué no; lo demás pregunta una vez al día. Las suscripciones se cobran solas.
     */
    fun preguntas(
        actuales: List<Compromiso>, anteriores: List<Compromiso>, config: Map<String, String>, hoy: LocalDate,
    ): List<Compromiso> {
        val atrasados = anteriores.filter { it.tipo == TipoCompromiso.PAGO_FIJO && !it.vence.isBefore(hoy.minusDays(DIAS_ATRASO)) }
        return (actuales + atrasados).filter { c ->
            if (c.hecho) return@filter false
            val r = leerRespuesta(config, c.clave)
            when (c.tipo) {
                TipoCompromiso.AHORRO -> r.razon.isBlank() && config[AHORRO_AUTOMATICO] != "1"
                TipoCompromiso.TARJETA -> !hoy.isBefore(c.vence.minusDays(DIAS_AVISO_TARJETA)) && r.preguntado != hoy.toString()
                TipoCompromiso.PAGO_FIJO -> !hoy.isBefore(c.vence) && r.preguntado != hoy.toString()
                TipoCompromiso.SUSCRIPCION -> false
            }
        }.distinctBy { it.clave }.sortedBy { it.tipo.ordinal }
    }

    /**
     * Pagos que confirmaste a mano y que el banco avisó después (hasta 5 días de diferencia):
     * devuelve los manuales que sobran. La detección normal de duplicados solo tolera 1 día.
     */
    fun confirmadosQueSobran(txs: List<Transaccion>, pagos: List<PagoFijo>): List<Transaccion> =
        txs.filter { !it.borrado && it.duplicadoDe == null && it.id.startsWith("pago-") }.filter { manual ->
            val pf = pagos.firstOrNull { manual.id.startsWith("pago-${it.id}-") }
            val nombre = pf?.comercio?.ifBlank { null } ?: manual.comercio
            txs.any {
                Calculos.cuenta(it) && Calculos.esGasto(it) && it.fuente != "manual" && it.moneda == manual.moneda &&
                    it.montoCentavos == manual.montoCentavos &&
                    abs(ChronoUnit.DAYS.between(LocalDate.parse(it.fecha), LocalDate.parse(manual.fecha))) <= DIAS_BANCO_TARDE &&
                    nombresParecidos(it.comercio, it.alias, nombre)
            }
        }
}
