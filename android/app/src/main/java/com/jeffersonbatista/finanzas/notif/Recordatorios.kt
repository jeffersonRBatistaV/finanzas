package com.jeffersonbatista.finanzas.notif

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.jeffersonbatista.finanzas.FinanzasApp
import com.jeffersonbatista.finanzas.R
import com.jeffersonbatista.finanzas.dominio.PagoFijo
import com.jeffersonbatista.finanzas.dominio.PagosFijos
import com.jeffersonbatista.finanzas.dominio.pesos
import com.jeffersonbatista.finanzas.widget.WidgetFinanzas
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Recordatorio mensual. Día ULTIMO = último día del mes. */
data class Recordatorio(val clave: String, val dia: Int, val hora: LocalTime, val titulo: String, val texto: String)

object Recordatorios {
    const val ULTIMO = 99
    private val MANANA = LocalTime.of(9, 0)
    private val TARDE = LocalTime.of(17, 30)

    /** Cambia el día: el widget debe mostrar el límite nuevo aunque no haya internet. */
    const val MEDIANOCHE = "medianoche"

    fun proximaMedianoche(ahora: LocalDateTime): LocalDateTime = ahora.toLocalDate().plusDays(1).atTime(0, 5)

    fun programarMedianoche(context: Context) = programar(context, MEDIANOCHE, proximaMedianoche(LocalDateTime.now()))

    /** Los de cada pago fijo más los de cobro, tarjeta y ahorro. */
    fun lista(pagos: List<PagoFijo> = PagosFijos.desde(emptyMap())): List<Recordatorio> = buildList {
        for ((i, h) in listOf(MANANA, TARDE).withIndex()) {
            pagos.forEach { p ->
                add(Recordatorio("${p.id}-$i", p.dia, h, "Pagar ${p.nombre.lowercase()}", "Toca pagar ${p.nombre.lowercase()}: ${pesos(p.montoCentavos, compacto = true)}."))
            }
            add(Recordatorio("tarjeta-preparar-$i", 20, h, "Preparar pago de la tarjeta", "Separa el pago de la tarjeta de crédito."))
            add(Recordatorio("tarjeta-limite-$i", 24, h, "Fecha límite de la tarjeta", "Hoy vence el pago de la tarjeta."))
        }
        add(Recordatorio("cobro-15", 15, TARDE, "Cobro del 15", "Separa el pago de la tarjeta y el ahorro."))
        add(Recordatorio("ahorro-16", 16, TARDE, "¿Ya ahorraste?", "Abre la app y confirma que moviste tu ahorro."))
        add(Recordatorio("cobro-30", 30, TARDE, "Cobro del 30", "Separa el dinero de los gastos y revisa la quincena."))
        add(Recordatorio("revision-mes", ULTIMO, TARDE, "Revisión mensual", "Revisa los gastos del mes por categoría."))
    }

    /** Próxima fecha y hora en que toca [r], a partir de [desde]. */
    fun proxima(r: Recordatorio, desde: LocalDateTime): LocalDateTime {
        var mes = desde.toLocalDate().withDayOfMonth(1)
        repeat(3) {
            val dia = if (r.dia == ULTIMO) mes.lengthOfMonth() else minOf(r.dia, mes.lengthOfMonth())
            val cuando = LocalDateTime.of(mes.withDayOfMonth(dia), r.hora)
            if (cuando.isAfter(desde)) return cuando
            mes = mes.plusMonths(1)
        }
        error("Sin próxima fecha")
    }

    fun programarTodos(context: Context) {
        val ahora = LocalDateTime.now()
        lista((context.applicationContext as FinanzasApp).prefs.pagosFijos).forEach { programar(context, it.clave, proxima(it, ahora)) }
        programarMedianoche(context)
    }

    private fun programar(context: Context, clave: String, cuando: LocalDateTime) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            context, clave.hashCode(),
            Intent(context, ReceptorRecordatorio::class.java).putExtra("clave", clave),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val ms = cuando.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val exactas = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        if (exactas) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        }
    }

    fun disparar(context: Context, clave: String) {
        val r = lista((context.applicationContext as FinanzasApp).prefs.pagosFijos).firstOrNull { it.clave == clave } ?: return
        Bandeja.anotar(context, r.titulo, r.texto, "plan")
        if (puedeNotificar(context)) {
            val n = NotificationCompat.Builder(context, Canales.RECORDATORIOS)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(r.titulo)
                .setContentText(r.texto)
                .setStyle(NotificationCompat.BigTextStyle().bigText(r.texto))
                .setContentIntent(intentAbrir(context, "plan", clave.hashCode()))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .build()
            try {
                NotificationManagerCompat.from(context).notify(clave.hashCode(), n)
            } catch (_: SecurityException) {
            }
        }
        programar(context, r.clave, proxima(r, LocalDateTime.now().plusMinutes(1)))
    }

    /** Recordatorios que tocan hoy o mañana (uno por título), para el aviso al abrir la app. */
    fun paraAviso(hoy: LocalDate, lista: List<Recordatorio> = lista()): List<Pair<LocalDate, Recordatorio>> =
        lista.map { proxima(it, hoy.atStartOfDay()).toLocalDate() to it }
            .filter { !it.first.isAfter(hoy.plusDays(1)) }
            .distinctBy { it.second.titulo }
            .sortedBy { it.first }

    fun proximosDesde(hoy: LocalDate, cantidad: Int = 4, lista: List<Recordatorio> = lista()): List<Pair<LocalDateTime, Recordatorio>> {
        val desde = hoy.atStartOfDay()
        // Los recordatorios de mañana y tarde del mismo día cuentan como uno.
        return lista.map { proxima(it, desde) to it }
            .distinctBy { it.second.titulo to it.first.toLocalDate() }
            .sortedBy { it.first }
            .take(cantidad)
    }
}

class ReceptorRecordatorio : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val clave = intent.getStringExtra("clave") ?: return
        if (clave != Recordatorios.MEDIANOCHE) return Recordatorios.disparar(context, clave)
        Recordatorios.programarMedianoche(context)
        val pendiente = goAsync()
        (context.applicationContext as FinanzasApp).scope.launch {
            try {
                WidgetFinanzas.actualizar(context.applicationContext)
            } finally {
                pendiente.finish()
            }
        }
    }
}

/** Tras reiniciar el teléfono o cambiar la hora, las alarmas se pierden: se vuelven a programar. */
class ReceptorArranque : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Recordatorios.programarTodos(context)
    }
}
