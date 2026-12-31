package com.jeffersonbatista.finanzas.dominio

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Cómo terminó la quincena pasada y a dónde debe ir lo que sobró: primero la tarjeta, luego las metas. */
data class Cierre(
    val quincena: Quincena,
    /** Lo que quedó sin gastar; negativo si te pasaste. */
    val sobrante: Long,
    val aTarjeta: Long,
    /** Id de la meta y monto. */
    val aMeta: Pair<String, Long>?,
    val nombreMeta: String,
    val subio: CambioCategoria?,
    val bajo: CambioCategoria?,
    val diasDentro: Int,
    val diasTotales: Int,
    val cumplidos: Int,
    val compromisos: Int,
) {
    val clave: String get() = claveDe(quincena)
    val pideMover: Boolean get() = aTarjeta > 0L || aMeta != null

    companion object {
        fun claveDe(q: Quincena) = "cierre-${q.inicio}"
    }
}

object Cierres {
    private const val DIAS_PARA_CERRAR = 7L
    private const val MINIMO = 100_00L
    /** Se guarda en la respuesta cuando el cierre ya no debe volver a salir. */
    const val CERRADO = "cerrado"

    /** El cierre por mostrar hoy, o null si no toca, si ya se respondió o si no hubo movimiento. */
    fun pendiente(f: Foto, hoy: LocalDate): Cierre? {
        val actual = Quincena.de(hoy)
        if (!f.hayIngresos || ChronoUnit.DAYS.between(actual.inicio, hoy) >= DIAS_PARA_CERRAR) return null
        val q = actual.anterior()
        if (Compromisos.leerRespuesta(f.config, Cierre.claveDe(q)).razon.isNotBlank()) return null
        if (f.transacciones.none { Calculos.cuenta(it) && q.contiene(LocalDate.parse(it.fecha)) }) return null
        return de(f, q, hoy)
    }

    fun de(f: Foto, q: Quincena, hoy: LocalDate): Cierre {
        val sobrante = f.resumen(hoy, q).disponible
        val deuda = Calculos.tarjeta(f.cortes, f.transacciones, f.presupuesto).balanceEstimado ?: 0L
        val mover = if (sobrante >= MINIMO) sobrante else 0L
        val aTarjeta = minOf(mover, deuda)
        val resto = mover - aTarjeta
        val meta = Calculos.metas(f.metas, f.aportes, f.presupuesto, hoy).firstOrNull { it.ahorrado < it.meta.metaCentavos }
        val aMeta = if (meta != null && resto > 0L) meta.meta.id to minOf(resto, meta.meta.metaCentavos - meta.ahorrado) else null
        // Sin una quincena anterior con la que comparar, todo "subiría"
        val cambios = Analisis.comparacion(f.categorias, f.transacciones, q, f.presupuesto.tasaUsdDop)
            .takeIf { l -> l.any { it.anterior > 0L } }.orEmpty()
        val limite = f.limite(hoy, q)
        val comp = f.compromisos(hoy, q).filter { it.tipo != TipoCompromiso.SUSCRIPCION }
        return Cierre(
            q, sobrante, aTarjeta, aMeta, meta?.meta?.nombre.orEmpty(),
            cambios.firstOrNull { it.diferencia > 0L }, cambios.firstOrNull { it.diferencia < 0L },
            limite.diasDentro, (ChronoUnit.DAYS.between(q.inicio, q.fin) + 1).toInt(),
            comp.count { it.hecho }, comp.size,
        )
    }
}
