package com.jeffersonbatista.finanzas.actualizacion

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import com.jeffersonbatista.finanzas.BuildConfig
import com.jeffersonbatista.finanzas.R
import com.jeffersonbatista.finanzas.data.Preferencias
import com.jeffersonbatista.finanzas.data.remote.Api
import com.jeffersonbatista.finanzas.data.remote.InfoVersion
import com.jeffersonbatista.finanzas.notif.Canales
import com.jeffersonbatista.finanzas.notif.intentAbrir
import com.jeffersonbatista.finanzas.notif.puedeNotificar
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Busca versiones nuevas de la app en el servidor y las instala.
 *
 * Android no deja instalar sin que la persona confirme: la app baja el APK, comprueba su
 * SHA-256 y abre el instalador del sistema, que pide un toque en "Actualizar".
 * La firma del APK nuevo debe ser la misma; si no, Android lo rechaza.
 */
class Actualizador(private val context: Context, private val api: Api, private val prefs: Preferencias) {

    val versionActual: Int get() = BuildConfig.VERSION_CODE
    val nombreActual: String get() = BuildConfig.VERSION_NAME

    /** La versión del servidor si es más nueva que la instalada. */
    suspend fun disponible(): InfoVersion? {
        val v = api.version() ?: return null
        prefs.ultimaRevisionVersion = System.currentTimeMillis()
        return v.takeIf { it.versionCode > versionActual }
    }

    /** Desde la sincronización periódica: como mucho cada 6 horas, y un aviso por versión. */
    suspend fun revisarYAvisar() {
        if (System.currentTimeMillis() - prefs.ultimaRevisionVersion < TimeUnit.HOURS.toMillis(6)) return
        val v = disponible() ?: return
        if (prefs.versionAvisada == v.versionCode) return
        prefs.versionAvisada = v.versionCode
        com.jeffersonbatista.finanzas.notif.Bandeja.anotar(
            context, "Nueva versión de Finanzas: ${v.versionName}", "Toca para instalarla. Tus datos se conservan.", DESTINO,
        )
        if (!puedeNotificar(context)) return
        val n = NotificationCompat.Builder(context, Canales.ACTUALIZACIONES)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("Nueva versión de Finanzas: ${v.versionName}")
            .setContentText("Toca para instalarla. Tus datos se conservan.")
            .setContentIntent(intentAbrir(context, DESTINO, ID_NOTIF))
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(ID_NOTIF, n)
        } catch (_: SecurityException) {
        }
    }

    fun puedeInstalar(): Boolean = context.packageManager.canRequestPackageInstalls()

    /** Abre el ajuste "Instalar apps desconocidas" para esta app. */
    fun pedirPermisoInstalar() {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /** Baja la versión [v], comprueba su hash y abre el instalador. */
    suspend fun instalar(v: InfoVersion) {
        val archivo = File(context.cacheDir, "actualizacion/finanzas.apk")
        val hash = api.bajarApk(archivo)
        if (!hash.equals(v.sha256, ignoreCase = true)) {
            archivo.delete()
            throw com.jeffersonbatista.finanzas.data.remote.ErrorApi("El archivo bajó incompleto. Inténtalo otra vez")
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.archivos", archivo)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        NotificationManagerCompat.from(context).cancel(ID_NOTIF)
    }

    companion object {
        const val DESTINO = "actualizar"
        private const val ID_NOTIF = 7001
    }
}
