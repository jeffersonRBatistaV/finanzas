package com.jeffersonbatista.finanzas.chat

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

@Serializable
data class LlamadaHerramienta(val id: String, val nombre: String, val argumentos: String)

@Serializable
data class AccionPropuesta(
    val nombre: String,
    val argumentos: String,
    val descripcion: String,
    val marcada: Boolean = true,
    /** Después de confirmar: null si salió bien, o el error. */
    val error: String? = null,
)

enum class EstadoPropuesta { PENDIENTE, HECHA, CANCELADA }

@Serializable
data class Propuesta(val acciones: List<AccionPropuesta>, val estado: EstadoPropuesta = EstadoPropuesta.PENDIENTE)

/**
 * Un mensaje del chat. [rol]: user, assistant, tool o nota (lo que la app le cuenta a la IA,
 * por ejemplo qué confirmaste; viaja pegado a tu siguiente mensaje).
 */
@Serializable
data class MensajeChat(
    val rol: String,
    val texto: String = "",
    val llamadas: List<LlamadaHerramienta> = emptyList(),
    val idLlamada: String? = null,
    val propuesta: Propuesta? = null,
    val error: Boolean = false,
    val fecha: Long = System.currentTimeMillis(),
) {
    /** Lo que se ve en pantalla: tus mensajes, las respuestas con texto, las tarjetas y los errores. */
    val visible: Boolean get() = rol == "user" || (rol == "assistant" && (texto.isNotBlank() || propuesta != null)) || error
}

object Conversacion {
    const val TURNOS = 20
    private val JSON = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    fun escribir(l: List<MensajeChat>): String = JSON.encodeToString(kotlinx.serialization.builtins.ListSerializer(MensajeChat.serializer()), l)

    fun leer(t: String): List<MensajeChat> =
        runCatching { JSON.decodeFromString(kotlinx.serialization.builtins.ListSerializer(MensajeChat.serializer()), t) }.getOrDefault(emptyList())

    fun sistema(contexto: String): String = """
        Eres el asistente de finanzas personales dentro de la app Finanzas de un usuario en República Dominicana.
        Hablas en español dominicano neutro, breve y claro. Montos en pesos (RD$) salvo que se diga otra cosa.
        La app empuja a ahorrar y no gastar de más: hay un límite diario, compromisos de cada quincena (ahorro, tarjeta, pagos fijos) y una mascota que come cuando el usuario ahorra.
        Datos de ahora:
        $contexto
        Reglas:
        - Para todo lo demás usa las herramientas de lectura, solo cuando hagan falta para responder. No inventes cifras.
        - Para cambiar algo usa las herramientas de acción: la app le muestra al usuario una tarjeta para confirmar. Nunca digas que ya está hecho; di que lo dejaste listo para confirmar.
        - Si el usuario pide varias cosas, propón todas en la misma respuesta.
        - Antes de corregir o borrar un movimiento, búscalo para tener su id. Si hay varios posibles, pregunta cuál.
        - No puedes cambiar el servidor, el token ni el bloqueo, instalar actualizaciones, vaciar la papelera ni exportar: si lo piden, explica que eso se hace en Ajustes.
        - Da consejos concretos basados en los datos del usuario.
        - Usa Markdown sencillo: negritas, listas y títulos cortos. Tablas solo pequeñas (máximo 3 columnas): la pantalla es angosta.
    """.trimIndent()

    /**
     * Lo que se manda a la IA: el sistema y los últimos [TURNOS] mensajes tuyos con sus respuestas.
     * De las vueltas anteriores solo van los textos; las herramientas, solo las de la vuelta actual.
     */
    fun paraIa(historial: List<MensajeChat>, sistema: String): JsonArray {
        val inicioTurno = historial.indexOfLast { it.rol == "user" }.coerceAtLeast(0)
        val usuarios = historial.withIndex().filter { it.value.rol == "user" }.map { it.index }
        val desde = usuarios.takeLast(TURNOS).firstOrNull() ?: 0
        val salida = mutableListOf<JsonObject>()
        salida += buildJsonObject { put("role", "system"); put("content", sistema) }
        var notas = mutableListOf<String>()
        historial.forEachIndexed { i, m ->
            if (i < desde || m.error) return@forEachIndexed
            val actual = i >= inicioTurno
            when (m.rol) {
                "nota" -> notas += m.texto
                "user" -> {
                    val texto = (notas.map { "(Nota de la app: $it)" } + m.texto).joinToString("\n")
                    notas = mutableListOf()
                    salida += buildJsonObject { put("role", "user"); put("content", texto) }
                }
                "assistant" -> if (actual && m.llamadas.isNotEmpty()) {
                    salida += buildJsonObject {
                        put("role", "assistant")
                        put("content", m.texto)
                        putJsonArray("tool_calls") {
                            m.llamadas.forEach { c ->
                                add(buildJsonObject {
                                    put("id", c.id); put("type", "function")
                                    putJsonObject("function") { put("name", c.nombre); put("arguments", c.argumentos) }
                                })
                            }
                        }
                    }
                } else if (m.texto.isNotBlank()) {
                    salida += buildJsonObject { put("role", "assistant"); put("content", m.texto) }
                }
                "tool" -> if (actual && m.idLlamada != null) {
                    salida += buildJsonObject { put("role", "tool"); put("tool_call_id", m.idLlamada); put("content", m.texto) }
                }
            }
        }
        return JsonArray(salida)
    }
}
