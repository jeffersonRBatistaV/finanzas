package com.jeffersonbatista.finanzas.notif

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.jeffersonbatista.finanzas.FinanzasApp
import com.jeffersonbatista.finanzas.R
import com.jeffersonbatista.finanzas.data.local.Transaccion
import com.jeffersonbatista.finanzas.dominio.Analisis
import com.jeffersonbatista.finanzas.dominio.Calculos
import com.jeffersonbatista.finanzas.dominio.Presupuesto
import com.jeffersonbatista.finanzas.dominio.Quincena
import com.jeffersonbatista.finanzas.dominio.pesos
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.IsoFields

/**
 * Resúmenes que llegan solos, para no tener que abrir la app:
 * - al cerrar cada quincena (día 14 y 29 por la noche, o a la mañana siguiente);
 * - cada domingo por la tarde, con la semana y lo que queda por día.
 */
object Resumenes {

    /** Texto del cierre de una quincena (puro, para poder probarlo). */
    fun textoCierre(q: Quincena, txs: List<Transaccion>, cats: Map<String, String>, p: Presupuesto): Pair<String, String> {
        val ingreso = (if (q.diaCobro == 15) p.ingreso15 else p.ingreso30) + Calculos.ingresosExtra(txs, q, p.tasaUsdDop)
        val apartado = if (q.diaCobro == 15) p.apartado15 else p.apartado30
        val gastado = maxOf(Analisis.totalDe(txs, q, p.tasaUsdDop), 0)
        val gastable = ingreso - apartado
        val titulo = when {
            gastable <= 0 -> "Cerró la quincena: gastaste ${pesos(gastado, compacto = true)}"
            gastado <= gastable -> "Quincena cerrada: te sobraron ${pesos(gastable - gastado, compacto = true)}"
            else -> "Quincena cerrada: te pasaste ${pesos(gastado - gastable, compacto = true)}"
        }
        val porCat = Calculos.gastoPorCategoria(txs, q, p.tasaUsdDop).filterValues { it > 0 }.entries.sortedByDescending { it.value }
        val mayor = porCat.firstOrNull()?.let { "Donde más: ${cats[it.key] ?: it.key} (${pesos(it.value, compacto = true)})." }.orEmpty()
        val anterior = Analisis.totalDe(txs, q.anterior(), p.tasaUsdDop)
        val frente = if (anterior > 0) {
            val dif = gastado - anterior
            if (dif > 0) " ${pesos(dif, compacto = true)} más que la anterior." else " ${pesos(-dif, compacto = true)} menos que la anterior."
        } else ""
        val texto = "Gastaste ${pesos(gastado, compacto = true)}" +
            (if (gastable > 0) " de ${pesos(gastable, compacto = true)} (${gastado * 100 / gastable}%)." else ".") +
            frente + " " + mayor
        return titulo to texto.trim()
    }

    fun textoSemana(hoy: LocalDate, txs: List<Transaccion>, cats: Map<String, String>, p: Presupuesto): Pair<String, String> {
        val desde = hoy.minusDays(6)
        val semana = txs.filter {
            Calculos.cuenta(it) && it.tipo == "gasto" && !LocalDate.parse(it.fecha).isBefore(desde) && !LocalDate.parse(it.fecha).isAfter(hoy)
        }
        val total = semana.sumOf { Calculos.enPesosDop(it, p.tasaUsdDop) }
        val mayor = semana.flatMap { Calculos.porCategoria(it, p.tasaUsdDop) }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, l) -> l.sum() }
            .maxByOrNull { it.value }
        val q = Quincena.de(hoy)
        val ingreso = (if (q.diaCobro == 15) p.ingreso15 else p.ingreso30) + Calculos.ingresosExtra(txs, q, p.tasaUsdDop)
        val apartado = if (q.diaCobro == 15) p.apartado15 else p.apartado30
        val ritmo = Analisis.ritmo(q, hoy, maxOf(Analisis.totalDe(txs, q, p.tasaUsdDop), 0), ingreso - apartado)
        val titulo = "Tu semana: ${pesos(total, compacto = true)} en ${semana.size} gasto(s)"
        val partes = mutableListOf<String>()
        mayor?.let { partes += "Donde más: ${cats[it.key] ?: it.key} (${pesos(it.value, compacto = true)})." }
        if (ritmo.gastable > 0 && ritmo.diasRestantes > 0) {
            partes += "Te quedan ${pesos(ritmo.porDia, compacto = true)} por día hasta el cobro."
        }
        return titulo to partes.joinToString(" ")
    }

    suspend fun revisar(app: FinanzasApp, ahora: LocalDateTime = LocalDateTime.now()) {
        val hoy = ahora.toLocalDate()
        val prefs = app.prefs
        val q = Quincena.de(hoy)
        // Cierre: la noche del último día, o al día siguiente si el teléfono no corrió a tiempo
        val cerrada = when {
            hoy == q.fin && ahora.hour >= 20 -> q
            !hoy.isAfter(q.inicio.plusDays(1)) -> q.anterior()
            else -> null
        }
        val avisos = mutableListOf<Triple<String, Int, Pair<String, String>>>()
        if (cerrada != null && !prefs.yaAvisado("cierre-${cerrada.inicio}")) {
            val txs = app.repo.todasLasTransacciones()
            val cats = app.repo.todasLasCategorias().associate { it.id to it.nombre }
            avisos += Triple("cierre-${cerrada.inicio}", 8101, textoCierre(cerrada, txs, cats, app.repo.presupuestoActual()))
        }
        val semana = "semana-${hoy.get(IsoFields.WEEK_BASED_YEAR)}-${hoy.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}"
        if (hoy.dayOfWeek == DayOfWeek.SUNDAY && ahora.hour >= 18 && !prefs.yaAvisado(semana)) {
            val txs = app.repo.todasLasTransacciones()
            val cats = app.repo.todasLasCategorias().associate { it.id to it.nombre }
            avisos += Triple(semana, 8102, textoSemana(hoy, txs, cats, app.repo.presupuestoActual()))
        }
        avisos.forEach { (clave, id, contenido) ->
            prefs.marcarAvisado(clave)
            notificar(app, id, contenido.first, contenido.second)
        }
    }

    private fun notificar(context: Context, id: Int, titulo: String, texto: String) {
        if (!puedeNotificar(context)) return
        val n = NotificationCompat.Builder(context, Canales.RESUMENES)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(titulo)
            .setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            .setContentIntent(intentAbrir(context, "analisis", id))
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, n)
        } catch (_: SecurityException) {
        }
    }
}
