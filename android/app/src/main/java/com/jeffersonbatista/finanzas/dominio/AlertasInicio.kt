package com.jeffersonbatista.finanzas.dominio

import com.jeffersonbatista.finanzas.data.local.Transaccion
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** Algo que pasó y que debe verse al abrir la app. Menor [gravedad] = más importante. */
data class AlertaInicio(val clave: String, val titulo: String, val texto: String, val gravedad: Int, val destino: String)

object AlertasInicio {
    const val MAXIMO = 5
    private const val DIAS_RECIENTE = 3L
    private const val MINIMO_DOBLE = 200_00L
    private const val MINIMO_RARO = 1_000_00L
    private const val HORAS_SIN_SYNC = 24L

    fun detectar(
        f: Foto,
        hoy: LocalDate,
        ahoraMs: Long,
        /** Última sincronización buena; null si no hay servidor configurado. */
        ultimaSyncMs: Long?,
        /** (fecha, título, texto) de lo que toca hoy o mañana. */
        recordatorios: List<Triple<LocalDate, String, String>> = emptyList(),
    ): List<AlertaInicio> {
        val q = Quincena.de(hoy)
        val r = f.resumen(hoy, q)
        val tarjetas = f.compromisos(hoy, q).filter { it.tipo == TipoCompromiso.TARJETA }
        val tasa = f.presupuesto.tasaUsdDop
        val l = mutableListOf<AlertaInicio>()

        r.categorias.forEach { e ->
            val tope = e.categoria.topeCentavos ?: return@forEach
            val c = e.categoria
            val llevas = "Llevas ${pesos(e.gastadoCentavos, compacto = true)} de ${pesos(tope, compacto = true)}."
            when (e.nivel) {
                // El gasto va en la clave: si vuelve a subir, vuelve a avisar
                Nivel.EXCEDIDO -> l += AlertaInicio("tope-${q.inicio}-${c.id}-${e.gastadoCentavos}", "Pasaste el tope de ${c.nombre}", llevas, 0, "movimientos")
                Nivel.AVISO -> l += AlertaInicio("cerca-${q.inicio}-${c.id}", "${c.nombre} está cerca del tope", llevas, 3, "movimientos")
                Nivel.OK -> {}
            }
        }
        if (f.hayIngresos && r.disponible < 0L) {
            l += AlertaInicio("sin-$hoy", "No te queda disponible", "Te faltan ${pesos(-r.disponible, compacto = true)} para cubrir esta quincena.", 0, "panel")
        }
        val limite = r.tarjeta.fechaLimite
        val deuda = r.tarjeta.balanceEstimado ?: 0L
        if (limite != null && deuda > 0L && (tarjetas.isEmpty() || tarjetas.any { !it.hecho })) {
            val faltan = ChronoUnit.DAYS.between(hoy, limite)
            // Con el balance al día siempre hay deuda: vencido es no haber pagado nada desde el corte
            val desde = limite.minusDays(Calculos.DIAS_CORTE_A_LIMITE)
            val pago = f.transacciones.any { !it.borrado && it.tipo == "pago_tarjeta" && !LocalDate.parse(it.fecha).isBefore(desde) }
            if (faltan in (if (pago) 0L else -10L)..3L) {
                val titulo = when {
                    faltan < 0L -> "El pago de la tarjeta está vencido"
                    faltan == 0L -> "La tarjeta vence hoy"
                    faltan == 1L -> "La tarjeta vence mañana"
                    else -> "La tarjeta vence en $faltan días"
                }
                l += AlertaInicio("tarjeta-$limite-$hoy", titulo, "Balance estimado: ${pesos(deuda, compacto = true)}.", 0, "plan")
            }
        }
        val gastos = f.transacciones.filter { Calculos.cuenta(it) && Calculos.esGasto(it) }
        val recientes = gastos.filter { ChronoUnit.DAYS.between(LocalDate.parse(it.fecha), hoy) in 0L..DIAS_RECIENTE }
        l += dobles(gastos, recientes, tasa)
        l += raros(gastos, recientes, tasa)
        Analisis.recurrentes(f.transacciones, tasa, hoy).forEach { rc ->
            val nuevo = rc.subioA ?: return@forEach
            l += AlertaInicio(
                "subio-${Analisis.claveComercio(rc.comercio)}-${rc.ultima}", "${nombreComercio(rc.comercio)} subió de precio",
                "De ${pesos(rc.montoTipico, compacto = true)} a ${pesos(nuevo, compacto = true)}.", 2, "analisis",
            )
        }
        if (ultimaSyncMs != null && ultimaSyncMs > 0L && ahoraMs - ultimaSyncMs > HORAS_SIN_SYNC * 3_600_000L) {
            l += AlertaInicio("sync-$hoy", "Más de un día sin sincronizar", "Puede faltar algún gasto. Revisa la conexión en Ajustes.", 2, "ajustes/conexion")
        }
        recordatorios.forEach { (fecha, titulo, texto) ->
            l += AlertaInicio("rec-$titulo-$fecha", titulo + if (fecha == hoy) "" else " (mañana)", texto, 4, "plan")
        }
        return l.sortedBy { it.gravedad }
    }

    private fun dobles(gastos: List<Transaccion>, recientes: List<Transaccion>, tasa: Double): List<AlertaInicio> =
        recientes.mapNotNull { a ->
            if (a.comercio.isBlank() || Calculos.enPesosDop(a, tasa) < MINIMO_DOBLE) return@mapNotNull null
            val b = gastos.firstOrNull { b ->
                (b.fecha < a.fecha || (b.fecha == a.fecha && b.id < a.id)) &&
                    a.montoCentavos == b.montoCentavos && a.moneda == b.moneda &&
                    Analisis.claveComercio(a.comercio) == Analisis.claveComercio(b.comercio) &&
                    abs(ChronoUnit.DAYS.between(LocalDate.parse(a.fecha), LocalDate.parse(b.fecha))) <= 1L
            } ?: return@mapNotNull null
            AlertaInicio(
                "doble-${b.id}-${a.id}", "¿Te cobraron dos veces?",
                "${nombreComercio(a.comercio)} cobró ${pesos(a.montoCentavos, a.moneda, compacto = true)} dos veces.", 1, "movimientos",
            )
        }

    private fun raros(gastos: List<Transaccion>, recientes: List<Transaccion>, tasa: Double): List<AlertaInicio> =
        recientes.filter { !it.id.startsWith("pago-") }.mapNotNull { t ->
            val monto = Calculos.enPesosDop(t, tasa)
            if (monto < MINIMO_RARO) return@mapNotNull null
            val previos = gastos.filter { it.id != t.id && it.fecha <= t.fecha }
            val clave = Analisis.claveComercio(t.comercio)
            val base = previos.filter { clave.isNotEmpty() && Analisis.claveComercio(it.comercio) == clave }.takeIf { it.size >= 4 }
                ?: previos.filter { it.categoriaId == t.categoriaId }.takeIf { it.size >= 4 }
                ?: return@mapNotNull null
            val mediana = base.map { Calculos.enPesosDop(it, tasa) }.sorted()[base.size / 2]
            if (mediana <= 0L || monto < mediana * 3) return@mapNotNull null
            AlertaInicio(
                "raro-${t.id}", "Gasto más alto de lo normal",
                "${nombreComercio(t.comercio).ifBlank { "Un gasto" }}: ${pesos(monto, compacto = true)}. Sueles gastar ${pesos(mediana, compacto = true)}.", 1, "movimientos",
            )
        }
}
