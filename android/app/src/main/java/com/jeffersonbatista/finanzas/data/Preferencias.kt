package com.jeffersonbatista.finanzas.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Ajustes del celular. El token queda en el almacenamiento privado de la app. */
class Preferencias(context: Context) {
    private val sp = context.getSharedPreferences("finanzas", Context.MODE_PRIVATE)

    var servidor: String
        get() = sp.getString("servidor", "https://finanzas.jeffersonbatista.lat").orEmpty()
        set(v) = sp.edit().putString("servidor", v.trim().trimEnd('/')).apply()

    var token: String
        get() = sp.getString("token", "").orEmpty()
        set(v) = sp.edit().putString("token", v.trim()).apply()

    /** Marca de tiempo del servidor de la última bajada completa. */
    var ultimaSync: Long
        get() = sp.getLong("ultima_sync", 0)
        set(v) = sp.edit().putLong("ultima_sync", v).apply()

    private val _estadoSync = MutableStateFlow(sp.getString("estado_sync", "Sin sincronizar").orEmpty())
    val estadoSync: StateFlow<String> = _estadoSync.asStateFlow()

    fun ponerEstadoSync(texto: String) {
        sp.edit().putString("estado_sync", texto).apply()
        _estadoSync.value = texto
    }

    /** Última versión de la app de la que ya se avisó, para no repetir la notificación. */
    var versionAvisada: Int
        get() = sp.getInt("version_avisada", 0)
        set(v) = sp.edit().putInt("version_avisada", v).apply()

    var ultimaRevisionVersion: Long
        get() = sp.getLong("ultima_revision_version", 0)
        set(v) = sp.edit().putLong("ultima_revision_version", v).apply()

    var ocultarMontos: Boolean
        get() = sp.getBoolean("ocultar_montos", false)
        set(v) = sp.edit().putBoolean("ocultar_montos", v).apply()

    /** Pedir huella o PIN del teléfono al abrir la app. */
    var bloqueo: Boolean
        get() = sp.getBoolean("bloqueo", false)
        set(v) = sp.edit().putBoolean("bloqueo", v).apply()

    /** Avisos que se mandan una sola vez (resúmenes de quincena y de semana). */
    fun yaAvisado(clave: String): Boolean = sp.getStringSet("avisados", emptySet())!!.contains(clave)

    fun marcarAvisado(clave: String) {
        val previos = sp.getStringSet("avisados", emptySet())!!.toMutableSet()
        previos += clave
        // Solo hacen falta los recientes
        val recortado = if (previos.size > 60) previos.sorted().takeLast(60).toSet() else previos
        sp.edit().putStringSet("avisados", recortado).apply()
    }

    var bienvenidaVista: Boolean
        get() = sp.getBoolean("bienvenida_vista", false)
        set(v) = sp.edit().putBoolean("bienvenida_vista", v).apply()

    val configurado: Boolean get() = servidor.startsWith("https://") && token.isNotEmpty()

    /** Últimas notificaciones de PayPal vistas, para revisar el formato si el parser falla. */
    fun registrarNotificacion(texto: String, entendida: Boolean) {
        val previas = registroNotificaciones().take(14)
        val linea = (if (entendida) "✓ " else "✗ ") + texto.replace('\n', ' ').take(200)
        sp.edit().putString("registro_paypal", (listOf(linea) + previas).joinToString("\n")).apply()
    }

    fun registroNotificaciones(): List<String> =
        sp.getString("registro_paypal", "").orEmpty().lines().filter { it.isNotBlank() }
}
