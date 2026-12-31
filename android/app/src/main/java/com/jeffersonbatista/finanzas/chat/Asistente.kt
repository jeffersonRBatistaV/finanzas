package com.jeffersonbatista.finanzas.chat

import com.jeffersonbatista.finanzas.dominio.Foto
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.LocalDate

/** Lo que devuelve la IA en una vuelta: texto y/o llamadas a herramientas. */
data class RespuestaIa(val texto: String, val llamadas: List<LlamadaHerramienta>)

fun interface ClienteIa {
    /** [nuevo]: true en la primera vuelta de tu mensaje (cuenta para el tope diario). */
    suspend fun enviar(mensajes: JsonArray, herramientas: List<JsonObject>, nuevo: Boolean): Pair<RespuestaIa, Int>
}

/** Convierte el mensaje de la IA (formato OpenAI) en [RespuestaIa]. */
fun respuestaDe(m: JsonObject): RespuestaIa {
    val texto = (m["content"] as? JsonPrimitive)?.contentOrNull.orEmpty()
    val llamadas = (m["tool_calls"] as? JsonArray).orEmpty().mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val fn = o["function"] as? JsonObject ?: return@mapNotNull null
        LlamadaHerramienta(
            id = (o["id"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null,
            nombre = (fn["name"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null,
            argumentos = (fn["arguments"] as? JsonPrimitive)?.contentOrNull ?: "{}",
        )
    }
    return RespuestaIa(texto, llamadas)
}

/**
 * Atiende un mensaje tuyo: le pasa la conversación a la IA, ejecuta las lecturas que pida y
 * repite hasta que responda. Si propone cambios válidos, termina ahí con una tarjeta para confirmar.
 */
class Asistente(private val ia: ClienteIa) {
    companion object {
        const val MAX_VUELTAS = 6
        const val PROPUESTO = "Propuesto al usuario en una tarjeta para confirmar. Todavía NO está hecho."
    }

    /** Devuelve los mensajes nuevos (sin el tuyo, que ya va en [historial]) y cuántos mensajes quedan hoy. */
    suspend fun responder(historial: List<MensajeChat>, foto: suspend () -> Foto, hoy: LocalDate): Pair<List<MensajeChat>, Int> {
        val nuevos = mutableListOf<MensajeChat>()
        var restantes = -1
        repeat(MAX_VUELTAS) { vuelta ->
            val f = foto()
            val sistema = Conversacion.sistema(Herramientas.contexto(f, hoy))
            val (r, quedan) = ia.enviar(Conversacion.paraIa(historial + nuevos, sistema), Herramientas.DEFINICIONES, vuelta == 0)
            restantes = quedan
            if (r.llamadas.isEmpty()) {
                nuevos += MensajeChat("assistant", r.texto.ifBlank { "…" })
                return nuevos to restantes
            }
            val propuestas = mutableListOf<AccionPropuesta>()
            var invalidas = 0
            val resultados = r.llamadas.map { c ->
                val args = argumentos(c.argumentos)
                if (c.nombre in Herramientas.LECTURA) {
                    runCatching { Herramientas.leer(c.nombre, args, f, hoy) }.getOrElse { "Error al leer: ${it.message}" }
                } else when (val rev = Acciones.revisar(c.nombre, args, f, hoy)) {
                    is Revision.Valida -> {
                        propuestas += AccionPropuesta(c.nombre, c.argumentos, rev.descripcion)
                        PROPUESTO
                    }
                    is Revision.Invalida -> {
                        invalidas++
                        "No se puede: ${rev.motivo}. Corrígelo o pregúntale al usuario."
                    }
                }
            }
            nuevos += MensajeChat("assistant", r.texto, r.llamadas, propuesta = propuestas.takeIf { it.isNotEmpty() }?.let { Propuesta(it) })
            r.llamadas.zip(resultados).forEach { (c, res) -> nuevos += MensajeChat("tool", res, idLlamada = c.id) }
            // Con cambios listos para confirmar (y nada que corregir) termina: no hace falta otra vuelta
            if (propuestas.isNotEmpty() && invalidas == 0) return nuevos to restantes
        }
        nuevos += MensajeChat("assistant", "Me enredé buscando la respuesta. ¿Me lo pides de otra forma?")
        return nuevos to restantes
    }
}
