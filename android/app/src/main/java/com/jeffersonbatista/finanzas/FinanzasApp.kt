package com.jeffersonbatista.finanzas

import android.app.Application
import com.jeffersonbatista.finanzas.data.Preferencias
import com.jeffersonbatista.finanzas.data.Repositorio
import com.jeffersonbatista.finanzas.data.local.BaseDatos
import com.jeffersonbatista.finanzas.data.remote.Api
import com.jeffersonbatista.finanzas.notif.Alertas
import com.jeffersonbatista.finanzas.notif.Canales
import com.jeffersonbatista.finanzas.notif.Recordatorios
import com.jeffersonbatista.finanzas.sync.Sincronizacion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Contenedor de dependencias de la app (sin framework de inyección: son pocas piezas). */
class FinanzasApp : Application() {
    lateinit var prefs: Preferencias
        private set
    lateinit var repo: Repositorio
        private set
    lateinit var alertas: Alertas
        private set

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        prefs = Preferencias(this)
        repo = Repositorio(BaseDatos.crear(this), prefs, Api({ prefs.servidor }, { prefs.token }))
        alertas = Alertas(this, repo)
        Canales.crear(this)
        Recordatorios.programarTodos(this)
        Sincronizacion.programarPeriodica(this)
        scope.launch { repo.asegurarSemilla() }
    }
}
