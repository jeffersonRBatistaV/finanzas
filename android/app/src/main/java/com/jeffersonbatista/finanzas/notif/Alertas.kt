package com.jeffersonbatista.finanzas.notif

import com.jeffersonbatista.finanzas.dominio.nombreComercio
import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.jeffersonbatista.finanzas.MainActivity
import com.jeffersonbatista.finanzas.R
import com.jeffersonbatista.finanzas.data.Repositorio
import com.jeffersonbatista.finanzas.data.local.Transaccion
import com.jeffersonbatista.finanzas.dominio.Calculos
import com.jeffersonbatista.finanzas.dominio.Nivel
import com.jeffersonbatista.finanzas.dominio.Quincena
import com.jeffersonbatista.finanzas.dominio.pesos
import java.time.LocalDate

object Canales {
    const val TOPE_EXCEDIDO = "tope_excedido"
    const val TOPE_AVISO = "tope_aviso"
    const val RECORDATORIOS = "recordatorios"
    const val SIN_CATEGORIA = "sin_categoria"
    const val ACTUALIZACIONES = "actualizaciones"
    const val RESUMENES = "resumenes"
    const val LIMITE = "limite_diario"

    fun crear(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(TOPE_EXCEDIDO, "Tope excedido", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Cada gasto nuevo en una categoría que pasó su tope"
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 400, 200, 400, 200, 400)
                },
                NotificationChannel(TOPE_AVISO, "Tope al 80%", NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(LIMITE, "Límite diario", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(RECORDATORIOS, "Recordatorios de pagos", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(SIN_CATEGORIA, "Gastos sin categoría", NotificationManager.IMPORTANCE_LOW),
                NotificationChannel(RESUMENES, "Resúmenes de quincena y semana", NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(ACTUALIZACIONES, "Actualizaciones de la app", NotificationManager.IMPORTANCE_DEFAULT),
            ),
        )
    }
}

/** Abre la app en una pestaña concreta. */
fun intentAbrir(context: Context, destino: String, codigo: Int): PendingIntent =
    PendingIntent.getActivity(
        context, codigo,
        Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_DESTINO, destino)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

fun puedeNotificar(context: Context): Boolean =
    Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

/**
 * Revisa los gastos nuevos contra los topes de la quincena.
 * - Al cruzar el 80%: un aviso.
 * - Por encima del 100%: alerta insistente (suena hasta que se toca) en cada gasto nuevo.
 */
class Alertas(private val context: Context, private val repo: Repositorio) {

    suspend fun revisarNuevas(silencioso: Boolean = false) {
        val nuevas = repo.transaccionesSinAlertar()
        if (nuevas.isEmpty()) return
        val hoy = LocalDate.now()
        val q = Quincena.de(hoy)
        if (!silencioso) {
            val todas = repo.todasLasTransacciones()
            val presupuesto = repo.presupuestoActual()
            val tasa = presupuesto.tasaUsdDop
            val listaCats = repo.todasLasCategorias()
            val cats = (if (presupuesto.arrastre) Calculos.conArrastre(listaCats, todas, q, tasa) else listaCats).associateBy { it.id }
            nuevas.filter { Calculos.esGasto(it) && Calculos.cuenta(it) && q.contiene(LocalDate.parse(it.fecha)) }
                .forEach { t -> evaluar(t, todas, cats, q, tasa) }
            if (nuevas.any { Calculos.esGasto(it) && Calculos.cuenta(it) && it.fecha == hoy.toString() }) avisarLimite(hoy)
        }
        repo.marcarAlertadas(nuevas.map { it.id })
    }

    /** Tras una compra de hoy que pasa el límite del día, dice cuánto baja el de mañana. */
    private suspend fun avisarLimite(hoy: LocalDate) {
        val l = repo.foto().limite(hoy)
        if (!l.pasado) return
        val manana = if (l.diasRestantes > 1) " Mañana puedes gastar ${pesos(l.limiteManana, compacto = true)}." else ""
        notificar(Canales.LIMITE, ID_LIMITE, "Te pasaste del límite de hoy", "Por ${pesos(-l.quedaHoy, compacto = true)}.$manana")
    }

    private companion object {
        const val ID_LIMITE = 8201
    }

    private fun evaluar(
        t: Transaccion,
        todas: List<Transaccion>,
        cats: Map<String, com.jeffersonbatista.finanzas.data.local.Categoria>,
        q: Quincena,
        tasa: Double,
    ) {
        // En un gasto dividido se evalúa la categoría que se lleva la parte mayor
        val (catId, parte) = Calculos.porCategoria(t, tasa).maxByOrNull { it.second } ?: return
        val cat = cats[catId] ?: return
        val tope = cat.topeCentavos ?: return
        val despues = Calculos.gastoPorCategoria(todas, q, tasa)[catId] ?: 0
        val antes = despues - parte
        val (_, nivelDespues) = Calculos.nivel(despues, tope)
        val (_, nivelAntes) = Calculos.nivel(antes, tope)
        val gasto = "${nombreComercio(t.comercio).ifBlank { cat.nombre }}: ${pesos(t.montoCentavos, t.moneda, compacto = true)}"
        when {
            nivelDespues == Nivel.EXCEDIDO -> notificar(
                Canales.TOPE_EXCEDIDO, t.id.hashCode(),
                "Pasaste el tope de ${cat.nombre}",
                "$gasto. Llevas ${pesos(despues, compacto = true)} de ${pesos(tope, compacto = true)} esta quincena.",
                insistente = true,
            )
            nivelDespues == Nivel.AVISO && nivelAntes == Nivel.OK -> notificar(
                Canales.TOPE_AVISO, t.id.hashCode(),
                "${cat.nombre} al ${(despues * 100 / tope)} %",
                "$gasto. Te quedan ${pesos(tope - despues, compacto = true)} hasta el ${q.fin.dayOfMonth}.",
            )
        }
    }

    private fun notificar(
        canal: String,
        id: Int,
        titulo: String,
        texto: String,
        insistente: Boolean = false,
        destino: String = "panel",
    ) {
        Bandeja.anotar(context, titulo, texto, destino)
        if (!puedeNotificar(context)) return
        val n = NotificationCompat.Builder(context, canal)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(titulo)
            .setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            .setContentIntent(intentAbrir(context, destino, id))
            .setAutoCancel(true)
            .setPriority(if (insistente) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(if (insistente) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_STATUS)
            .build()
        if (insistente) n.flags = n.flags or Notification.FLAG_INSISTENT
        try {
            NotificationManagerCompat.from(context).notify(id, n)
        } catch (_: SecurityException) {
            // Permiso retirado mientras corría: no hay nada más que hacer.
        }
    }
}
