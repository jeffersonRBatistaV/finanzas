package com.jeffersonbatista.finanzas.chat

import com.jeffersonbatista.finanzas.data.local.Categoria
import com.jeffersonbatista.finanzas.data.local.Meta
import com.jeffersonbatista.finanzas.data.local.Transaccion
import com.jeffersonbatista.finanzas.dominio.Foto
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ChatTest {
    private val hoy = LocalDate.parse("2026-12-07")
    private val config = mapOf("ingreso_quincena_15" to "15000", "ingreso_quincena_30" to "15000", "pago_tarjeta_mensual" to "0")
    private val banco = Transaccion(id = "b1", tipo = "gasto", montoCentavos = 120_000, fecha = "2026-12-05", comercio = "SIRENA", categoriaId = "otros", fuente = "popular")
    private val manual = Transaccion(id = "m1", tipo = "gasto", montoCentavos = 50_000, fecha = "2026-12-06", comercio = "Gasolina", categoriaId = "otros")
    private val foto = Foto(
        listOf(Categoria("otros", "Otros"), Categoria("comida", "Comida")), listOf(banco, manual), emptyList(), emptyList(),
        listOf(Meta("emergencia", "Emergencia", 10_000_000, 200_000)), config,
    )

    private fun revisar(nombre: String, json: String) = Acciones.revisar(nombre, argumentos(json), foto, hoy)

    @Test fun anotarValidaYDescribe() {
        val r = revisar("anotar_movimiento", """{"tipo":"gasto","monto":500,"comercio":"Gasolina","categoria_id":"comida"}""")
        assertEquals(Revision.Valida("Anotar gasto de RD$500 en Gasolina, hoy (Comida)"), r)
    }

    @Test fun anotarRechazaMontoYFechaFutura() {
        assertTrue(revisar("anotar_movimiento", """{"tipo":"gasto","monto":0,"comercio":"X"}""") is Revision.Invalida)
        assertTrue(revisar("anotar_movimiento", """{"tipo":"gasto","monto":5,"comercio":"X","fecha":"2026-12-09"}""") is Revision.Invalida)
        assertTrue(revisar("anotar_movimiento", """{"tipo":"gasto","monto":5,"comercio":"X","categoria_id":"nada"}""") is Revision.Invalida)
    }

    @Test fun delBancoSoloCategoriaYNota() {
        assertTrue(revisar("corregir_movimiento", """{"id":"b1","monto":10}""") is Revision.Invalida)
        assertTrue(revisar("corregir_movimiento", """{"id":"b1","categoria_id":"comida","nota":"súper"}""") is Revision.Valida)
        assertTrue(revisar("corregir_movimiento", """{"id":"m1","monto":10}""") is Revision.Valida)
    }

    @Test fun dividirDebeSumarElTotal() {
        assertTrue(revisar("dividir_movimiento", """{"id":"b1","partes":[{"categoria_id":"comida","monto":1000},{"categoria_id":"otros","monto":100}]}""") is Revision.Invalida)
        assertTrue(revisar("dividir_movimiento", """{"id":"b1","partes":[{"categoria_id":"comida","monto":1000},{"categoria_id":"otros","monto":200}]}""") is Revision.Valida)
    }

    @Test fun presupuestoSoloClavesPermitidas() {
        assertTrue(revisar("cambiar_presupuesto", """{"clave":"token","valor":"x"}""") is Revision.Invalida)
        assertTrue(revisar("cambiar_presupuesto", """{"clave":"ingreso_quincena_15","valor":"20,000"}""") is Revision.Valida)
        assertTrue(revisar("instalar_actualizacion", "{}") is Revision.Invalida)
    }

    @Test fun buscarMovimientosFiltraPorTexto() {
        val r = kotlinx.serialization.json.Json.parseToJsonElement(Herramientas.leer("buscar_movimientos", argumentos("""{"texto":"sirena"}"""), foto, hoy)).jsonObject
        assertEquals("1", r["total_encontrados"]!!.jsonPrimitive.content)
    }

    @Test fun lasDefinicionesNoIncluyenLoPeligroso() {
        val nombres = Herramientas.DEFINICIONES.map { it["function"]!!.jsonObject["name"]!!.jsonPrimitive.content }
        assertTrue(nombres.none { it.contains("token") || it.contains("servidor") || it.contains("exportar") || it.contains("actualiz") })
        assertTrue(Herramientas.LECTURA.all { it in nombres })
    }

    @Test fun paraIaMandaSoloLasHerramientasDelTurnoActual() {
        val h = listOf(
            MensajeChat("user", "hola"),
            MensajeChat("assistant", "", listOf(LlamadaHerramienta("c1", "categorias", "{}"))),
            MensajeChat("tool", "[...]", idLlamada = "c1"),
            MensajeChat("assistant", "Tienes 2 categorías"),
            MensajeChat("nota", "El usuario confirmó."),
            MensajeChat("user", "gracias"),
            MensajeChat("assistant", "", listOf(LlamadaHerramienta("c2", "metas", "{}"))),
            MensajeChat("tool", "[]", idLlamada = "c2"),
        )
        val m = Conversacion.paraIa(h, "sis")
        val roles = m.map { it.jsonObject["role"]!!.jsonPrimitive.content }
        assertEquals(listOf("system", "user", "assistant", "user", "assistant", "tool"), roles)
        assertTrue(m[3].jsonObject["content"]!!.jsonPrimitive.content.startsWith("(Nota de la app: El usuario confirmó.)"))
    }

    private class IaFalsa(val respuestas: MutableList<RespuestaIa>) : ClienteIa {
        val nuevos = mutableListOf<Boolean>()
        override suspend fun enviar(mensajes: JsonArray, herramientas: List<JsonObject>, nuevo: Boolean): Pair<RespuestaIa, Int> {
            nuevos += nuevo
            return respuestas.removeAt(0) to 40
        }
    }

    @Test fun leeYLuegoResponde() = runBlocking {
        val ia = IaFalsa(mutableListOf(
            RespuestaIa("", listOf(LlamadaHerramienta("c1", "metas", "{}"))),
            RespuestaIa("Vas bien", emptyList()),
        ))
        val (nuevos, quedan) = Asistente(ia).responder(listOf(MensajeChat("user", "¿metas?")), { foto }, hoy)
        assertEquals(listOf(true, false), ia.nuevos)
        assertEquals(40, quedan)
        assertEquals("Vas bien", nuevos.last().texto)
        assertTrue(nuevos.any { it.rol == "tool" && it.texto.contains("Emergencia") })
    }

    @Test fun losCambiosTerminanEnUnaTarjetaSinHacerNada() = runBlocking {
        val ia = IaFalsa(mutableListOf(
            RespuestaIa("Listo para confirmar", listOf(
                LlamadaHerramienta("c1", "anotar_movimiento", """{"tipo":"gasto","monto":500,"comercio":"Gasolina"}"""),
                LlamadaHerramienta("c2", "crear_categoria", """{"nombre":"Delivery","tope":3000}"""),
            )),
        ))
        val (nuevos, _) = Asistente(ia).responder(listOf(MensajeChat("user", "anota y crea")), { foto }, hoy)
        val tarjeta = nuevos.first { it.propuesta != null }.propuesta!!
        assertEquals(2, tarjeta.acciones.size)
        assertEquals(EstadoPropuesta.PENDIENTE, tarjeta.estado)
        assertTrue(nuevos.filter { it.rol == "tool" }.all { it.texto == Asistente.PROPUESTO })
        assertTrue(ia.respuestas.isEmpty())
    }

    @Test fun unaAccionInvalidaVuelveALaIa() = runBlocking {
        val ia = IaFalsa(mutableListOf(
            RespuestaIa("", listOf(LlamadaHerramienta("c1", "borrar_movimiento", """{"id":"no-existe"}"""))),
            RespuestaIa("¿Cuál movimiento?", emptyList()),
        ))
        val (nuevos, _) = Asistente(ia).responder(listOf(MensajeChat("user", "borra eso")), { foto }, hoy)
        assertNull(nuevos.firstNotNullOfOrNull { it.propuesta })
        assertEquals("¿Cuál movimiento?", nuevos.last().texto)
        assertNotNull(nuevos.firstOrNull { it.rol == "tool" && it.texto.startsWith("No se puede") })
    }

    @Test fun leeLaRespuestaDeLaIa() {
        val m = kotlinx.serialization.json.Json.parseToJsonElement(
            """{"role":"assistant","content":null,"tool_calls":[{"id":"x","type":"function","function":{"name":"metas","arguments":"{}"}}]}""",
        ).jsonObject
        assertEquals(RespuestaIa("", listOf(LlamadaHerramienta("x", "metas", "{}"))), respuestaDe(m))
    }
}
