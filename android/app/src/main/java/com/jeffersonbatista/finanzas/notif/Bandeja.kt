package com.jeffersonbatista.finanzas.notif

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** Una notificación que la app mandó, para volver a verla desde la campanita. */
@Serializable
data class Aviso(val ms: Long, val titulo: String, val texto: String, val destino: String)

/**
 * Historial de notificaciones, en `files/bandeja.json`. Se guarda aunque el permiso de notificar
 * esté apagado: así lo que la app quiso decirte se puede ver dentro de ella.
 */
object Bandeja {
    const val MAXIMO = 100
    const val DIAS = 30L

    private val json = Json { ignoreUnknownKeys = true }
    private val _avisos = MutableStateFlow<List<Aviso>?>(null)

    /** Más nuevos primero. */
    fun avisos(context: Context): StateFlow<List<Aviso>?> {
        if (_avisos.value == null) synchronized(this) { if (_avisos.value == null) _avisos.value = leer(archivo(context)) }
        return _avisos.asStateFlow()
    }

    fun anotar(context: Context, titulo: String, texto: String, destino: String, ahoraMs: Long = System.currentTimeMillis()) {
        synchronized(this) {
            val f = archivo(context)
            val previos = _avisos.value ?: leer(f)
            val nuevos = recortar(listOf(Aviso(ahoraMs, titulo, texto, destino)) + previos, ahoraMs)
            _avisos.value = nuevos
            runCatching { f.writeText(escribir(nuevos)) }
        }
    }

    fun borrarTodo(context: Context) {
        synchronized(this) {
            _avisos.value = emptyList()
            archivo(context).delete()
        }
    }

    /** Solo los últimos [DIAS] días y como mucho [MAXIMO], más nuevos primero. */
    fun recortar(l: List<Aviso>, ahoraMs: Long): List<Aviso> {
        val desde = ahoraMs - TimeUnit.DAYS.toMillis(DIAS)
        return l.filter { it.ms >= desde }.sortedByDescending { it.ms }.take(MAXIMO)
    }

    /** "Hoy, 3:40 p. m.", "Ayer, 9:05 a. m." o "12 dic, 8:00 p. m.". */
    fun cuando(momento: LocalDateTime, hoy: LocalDate): String {
        val dia = momento.toLocalDate()
        val h = momento.hour % 12
        val hora = "${if (h == 0) 12 else h}:%02d ${if (momento.hour < 12) "a. m." else "p. m."}".format(momento.minute)
        val fecha = when (dia) {
            hoy -> "Hoy"
            hoy.minusDays(1) -> "Ayer"
            else -> "${dia.dayOfMonth} ${MESES[dia.monthValue - 1]}"
        }
        return "$fecha, $hora"
    }

    private val MESES = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sept", "oct", "nov", "dic")

    fun escribir(l: List<Aviso>): String = json.encodeToString(l)

    fun leer(texto: String): List<Aviso> = runCatching { json.decodeFromString<List<Aviso>>(texto) }.getOrDefault(emptyList())

    private fun leer(f: File): List<Aviso> = if (f.exists()) leer(runCatching { f.readText() }.getOrDefault("")) else emptyList()

    private fun archivo(context: Context) = File(context.applicationContext.filesDir, "bandeja.json")
}
