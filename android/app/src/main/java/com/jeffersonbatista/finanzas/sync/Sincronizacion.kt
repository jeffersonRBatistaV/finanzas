package com.jeffersonbatista.finanzas.sync

import com.jeffersonbatista.finanzas.dominio.motivo
import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.jeffersonbatista.finanzas.FinanzasApp
import com.jeffersonbatista.finanzas.data.remote.ErrorApi
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Sube y baja cambios. Si no hay red o el servidor no responde, reintenta más tarde. */
class TrabajoSync(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as FinanzasApp
        if (!app.prefs.configurado) return Result.success()
        return try {
            val primera = app.repo.sincronizar()
            app.alertas.revisarNuevas(silencioso = primera)
            com.jeffersonbatista.finanzas.widget.WidgetFinanzas.actualizar(app)
            try {
                com.jeffersonbatista.finanzas.notif.Resumenes.revisar(app)
            } catch (_: Exception) {
            }
            try {
                app.actualizador.revisarYAvisar()
            } catch (_: Exception) {
                // Revisar versiones nunca debe hacer fallar la sincronización
            }
            Result.success()
        } catch (e: ErrorApi) {
            app.prefs.ponerEstadoSync("No se pudo sincronizar. ${motivo(e)}")
            if (e.codigo == 401 || e.codigo == 503) Result.failure() else Result.retry()
        } catch (e: IOException) {
            app.prefs.ponerEstadoSync("Sin conexión con el servidor. Se reintentará sola.")
            Result.retry()
        } catch (e: Exception) {
            app.prefs.ponerEstadoSync("No se pudo sincronizar. ${motivo(e)}")
            Result.retry()
        }
    }
}

object Sincronizacion {
    private const val PERIODICA = "sync-periodica"
    private const val INMEDIATA = "sync-inmediata"

    private val red = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun programarPeriodica(context: Context) {
        val req = PeriodicWorkRequestBuilder<TrabajoSync>(15, TimeUnit.MINUTES)
            .setConstraints(red)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODICA, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** Pide una sincronización en cuanto haya red (tras un cambio local o al abrir la app). */
    fun pronto(context: Context) {
        val req = OneTimeWorkRequestBuilder<TrabajoSync>()
            .setConstraints(red)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(INMEDIATA, ExistingWorkPolicy.REPLACE, req)
    }
}
