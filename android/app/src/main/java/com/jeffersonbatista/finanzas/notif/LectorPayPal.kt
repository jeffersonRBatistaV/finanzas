package com.jeffersonbatista.finanzas.notif

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.jeffersonbatista.finanzas.FinanzasApp
import com.jeffersonbatista.finanzas.dominio.PayPalNotif
import com.jeffersonbatista.finanzas.sync.Sincronizacion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/**
 * Lee solo las notificaciones de la app de PayPal. Todas las demás se ignoran sin leerlas.
 * El usuario debe activar el acceso en Ajustes del sistema → Acceso a notificaciones.
 */
class LectorPayPal : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName != PayPalNotif.PAQUETE) return
        val extras = sbn.notification.extras
        val texto = listOfNotNull(
            extras.getCharSequence(Notification.EXTRA_TITLE),
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT),
        ).joinToString(" ").trim()
        if (texto.isEmpty()) return

        val app = application as FinanzasApp
        val pago = PayPalNotif.parsear(texto)
        app.prefs.registrarNotificacion(texto, pago != null)
        if (pago == null) return

        val fecha = Instant.ofEpochMilli(sbn.postTime).atZone(ZoneId.systemDefault()).toLocalDate()
        // Mismo pago repetido (la app de PayPal a veces actualiza la notificación) = mismo id.
        val id = UUID.nameUUIDFromBytes("paypal|$fecha|${pago.montoCentavos}|${pago.moneda}|${pago.comercio}".toByteArray())
        scope.launch {
            app.repo.anotar(
                tipo = "gasto", montoCentavos = pago.montoCentavos, fecha = fecha, comercio = pago.comercio,
                moneda = pago.moneda, fuente = "paypal_notif", id = id.toString(),
            )
            app.alertas.revisarNuevas()
            Sincronizacion.pronto(applicationContext)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
