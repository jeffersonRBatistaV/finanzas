package com.jeffersonbatista.finanzas.chat

import com.jeffersonbatista.finanzas.data.local.Transaccion
import com.jeffersonbatista.finanzas.dominio.Analisis
import com.jeffersonbatista.finanzas.dominio.Calculos
import com.jeffersonbatista.finanzas.dominio.Cierres
import com.jeffersonbatista.finanzas.dominio.Consejos
import com.jeffersonbatista.finanzas.dominio.Foto
import com.jeffersonbatista.finanzas.dominio.Limite
import com.jeffersonbatista.finanzas.dominio.Guia
import com.jeffersonbatista.finanzas.dominio.Mascota
import com.jeffersonbatista.finanzas.dominio.Presupuesto
import com.jeffersonbatista.finanzas.dominio.Quincena
import com.jeffersonbatista.finanzas.dominio.normalizar
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.time.LocalDate
import kotlin.math.roundToLong

/** Un parámetro de una herramienta, en el formato de funciones de OpenAI/DeepSeek. */
private data class P(val nombre: String, val tipo: String, val desc: String, val requerido: Boolean = false, val enum: List<String>? = null)

/**
 * Lo que el chat puede usar. Las de lectura se ejecutan solas con los datos del celular; las de
 * escritura nunca se hacen sin tu confirmación: solo se validan y se muestran en una tarjeta.
 * Fuera del chat a propósito: servidor/token/bloqueo, actualizaciones, borrar para siempre y exportar.
 */
object Herramientas {
    private fun def(nombre: String, desc: String, vararg ps: P, extra: Map<String, JsonObject> = emptyMap()) = buildJsonObject {
        put("type", "function")
        putJsonObject("function") {
            put("name", nombre)
            put("description", desc)
            putJsonObject("parameters") {
                put("type", "object")
                putJsonObject("properties") {
                    ps.forEach { p ->
                        putJsonObject(p.nombre) {
                            put("type", p.tipo)
                            put("description", p.desc)
                            p.enum?.let { e -> putJsonArray("enum") { e.forEach { add(JsonPrimitive(it)) } } }
                        }
                    }
                    extra.forEach { (k, v) -> put(k, v) }
                }
                putJsonArray("required") { ps.filter { it.requerido }.forEach { add(JsonPrimitive(it.nombre)) } }
            }
        }
    }

    private val FECHA = P("fecha", "string", "AAAA-MM-DD; si falta, hoy")
    private val ID_MOV = P("id", "string", "id del movimiento (de buscar_movimientos)", true)

    val LECTURA = setOf(
        "resumen_quincena", "buscar_movimientos", "categorias", "metas", "pagos_fijos",
        "historial", "tarjeta", "presupuesto", "consejos", "analisis", "efecto_de_gasto", "mascota",
    )

    val DEFINICIONES: List<JsonObject> = listOf(
        def("resumen_quincena", "Entró, apartado, gastado y disponible de una quincena, gasto por categoría con topes, compromisos (ahorro, tarjeta, pagos fijos) y si hay cierre pendiente.", P("fecha", "string", "Un día de la quincena (AAAA-MM-DD); si falta, la actual")),
        def(
            "buscar_movimientos", "Busca movimientos (gastos, ingresos, reembolsos, pagos de tarjeta). Devuelve los más recientes primero.",
            P("desde", "string", "AAAA-MM-DD"), P("hasta", "string", "AAAA-MM-DD"),
            P("texto", "string", "Parte del comercio, alias o nota"), P("categoria_id", "string", "Filtra por categoría"),
            P("tipo", "string", "Filtra por tipo", enum = listOf("gasto", "ingreso", "reembolso", "pago_tarjeta")),
            P("borrados", "boolean", "true para buscar en la papelera"), P("max", "integer", "Máximo de resultados (por defecto 30, tope 100)"),
        ),
        def("categorias", "Categorías con id, tope por quincena y lo gastado en la quincena actual."),
        def("metas", "Metas de ahorro: id, meta, ahorrado, aporte mensual, porcentaje y fecha estimada."),
        def("pagos_fijos", "Pagos fijos mensuales: id, nombre, monto, día y cómo aparece en el banco."),
        def("historial", "Gastado e ingreso de las últimas quincenas.", P("quincenas", "integer", "Cuántas (por defecto 6, tope 24)")),
        def("tarjeta", "Estado de la tarjeta de crédito: balance al corte, fecha límite, pagado, balance estimado y meses para salir."),
        def("presupuesto", "Configuración del presupuesto: ingresos por quincena, pago de tarjeta, tasa USD, tasa de interés, arrastre de sobrantes."),
        def("consejos", "Consejos calculados por la app a partir de tus datos."),
        def("analisis", "Comercios donde más gastas en la quincena, cobros recurrentes y cambios por categoría contra la quincena anterior.", P("fecha", "string", "Un día de la quincena; si falta, la actual")),
        def("efecto_de_gasto", "Qué pasa con el límite de hoy y de mañana si gastas un monto. Úsala para '¿puedo comprar X?'.", P("monto", "number", "Monto en pesos", true)),
        def("mascota", "Estado de la mascota (dragón que come cuando ahorras): hambre, nivel, XP, racha, qué hacer hoy para alimentarlo, cómo subir de nivel y últimos eventos."),

        def(
            "anotar_movimiento", "Propone anotar un movimiento a mano.",
            P("tipo", "string", "Tipo", true, listOf("gasto", "ingreso", "reembolso", "pago_tarjeta")),
            P("monto", "number", "Monto (en la moneda indicada)", true), P("comercio", "string", "Comercio o descripción", true),
            FECHA, P("categoria_id", "string", "Categoría (solo gasto/reembolso); si falta, la app la adivina"),
            P("nota", "string", "Nota"), P("moneda", "string", "Moneda", enum = listOf("DOP", "USD")),
        ),
        def(
            "corregir_movimiento", "Propone corregir un movimiento. A los leídos del banco solo se les puede cambiar categoría y nota.",
            ID_MOV, P("tipo", "string", "Nuevo tipo", enum = listOf("gasto", "ingreso", "reembolso", "pago_tarjeta")),
            P("monto", "number", "Nuevo monto"), P("fecha", "string", "Nueva fecha AAAA-MM-DD"), P("comercio", "string", "Nuevo comercio"),
            P("categoria_id", "string", "Nueva categoría"), P("nota", "string", "Nueva nota"),
        ),
        def("cambiar_categoria", "Propone cambiar la categoría de un movimiento; los demás sin categoría del mismo comercio toman la misma.", ID_MOV, P("categoria_id", "string", "Categoría", true)),
        def(
            "dividir_movimiento", "Propone repartir un gasto entre varias categorías. Las partes deben sumar el monto del gasto.", ID_MOV,
            extra = mapOf(
                "partes" to buildJsonObject {
                    put("type", "array")
                    put("description", "Partes: categoría y monto en pesos")
                    putJsonObject("items") {
                        put("type", "object")
                        putJsonObject("properties") {
                            putJsonObject("categoria_id") { put("type", "string") }
                            putJsonObject("monto") { put("type", "number") }
                        }
                    }
                },
            ),
        ),
        def("borrar_movimiento", "Propone mandar un movimiento a la papelera (se puede recuperar).", ID_MOV),
        def("restaurar_movimiento", "Propone sacar un movimiento de la papelera.", ID_MOV),
        def(
            "crear_categoria", "Propone crear una categoría.", P("nombre", "string", "Nombre", true),
            P("tope", "number", "Tope por quincena en pesos (opcional)"), P("comercios", "string", "Comercios que van ahí, separados por coma"),
        ),
        def("editar_categoria", "Propone cambiar nombre o tope de una categoría. tope 0 la deja sin tope.", P("id", "string", "id de la categoría", true), P("nombre", "string", "Nuevo nombre"), P("tope", "number", "Nuevo tope en pesos; 0 = sin tope")),
        def("borrar_categoria", "Propone borrar una categoría (sus gastos pasan a Otros).", P("id", "string", "id de la categoría", true)),
        def(
            "guardar_pago_fijo", "Propone crear o editar un pago fijo mensual.", P("id", "string", "id para editar uno existente; si falta, se crea"),
            P("nombre", "string", "Nombre", true), P("monto", "number", "Monto en pesos", true), P("dia", "integer", "Día del mes (1-31)", true),
            P("comercio", "string", "Cómo aparece en los correos del banco"),
        ),
        def("quitar_pago_fijo", "Propone desactivar un pago fijo.", P("id", "string", "id del pago fijo", true)),
        def(
            "guardar_meta", "Propone crear o editar una meta de ahorro.", P("id", "string", "id para editar; si falta, se crea"),
            P("nombre", "string", "Nombre", true), P("meta", "number", "Monto objetivo en pesos", true), P("aporte_mensual", "number", "Aporte mensual en pesos", true),
        ),
        def("borrar_meta", "Propone borrar una meta.", P("id", "string", "id de la meta", true)),
        def("aportar_ahorro", "Propone registrar dinero apartado para una meta.", P("monto", "number", "Monto en pesos", true), P("meta_id", "string", "Meta; si falta, el fondo de emergencia"), FECHA),
        def(
            "responder_compromiso", "Propone responder un compromiso de la quincena (ahorro, tarjeta, pago fijo): hecho, posponer o decir por qué no se pudo.",
            P("clave", "string", "clave del compromiso (de resumen_quincena)", true),
            P("respuesta", "string", "Qué hacer", true, listOf("hecho", "posponer", "no_pude")),
            P("razon", "string", "Por qué no se pudo (mínimo 10 letras), solo con no_pude"),
        ),
        def(
            "cerrar_quincena", "Propone responder el cierre de la quincena pasada: mover lo que sobró a la tarjeta y metas, o dejarlo así.",
            P("respuesta", "string", "Qué hacer", true, listOf("mover", "dejar")),
        ),
        def(
            "cambiar_presupuesto", "Propone cambiar un valor del presupuesto.",
            P("clave", "string", "Qué valor", true, Presupuesto.CLAVES.keys.toList() + "arrastre_sobrantes"),
            P("valor", "string", "Nuevo valor: pesos para montos, número para tasas, 1/0 para arrastre_sobrantes", true),
        ),
        def("ocultar_montos", "Propone ocultar o mostrar los montos en la app.", P("ocultar", "boolean", "true para ocultar", true)),
        def("sincronizar", "Propone sincronizar ahora con el servidor."),
        def("nombrar_mascota", "Propone ponerle o cambiarle el nombre a la mascota.", P("nombre", "string", "Nombre (máximo 20 letras)", true)),
    )

    // ---------- Lectura ----------

    private fun p(c: Long): Double = c / 100.0

    private fun fecha(a: JsonObject, clave: String = "fecha"): LocalDate? =
        a.texto(clave)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    private fun mov(t: Transaccion, f: Foto) = buildJsonObject {
        put("id", t.id)
        put("fecha", t.fecha)
        put("tipo", t.tipo)
        put("monto", p(t.montoCentavos))
        if (t.moneda != "DOP") put("moneda", t.moneda)
        put("comercio", t.alias.ifBlank { t.comercio })
        t.categoriaId?.let { id -> put("categoria", f.categorias.firstOrNull { it.id == id }?.nombre ?: id); put("categoria_id", id) }
        if (t.nota.isNotBlank()) put("nota", t.nota)
        if (t.partes.isNotBlank()) put("dividido", true)
        put("del_banco", t.fuente != "manual")
        if (t.duplicadoDe != null) put("duplicado", true)
        if (t.borrado) put("en_papelera", true)
    }

    /** Ejecuta una herramienta de lectura y devuelve JSON compacto para la IA. */
    fun leer(nombre: String, a: JsonObject, f: Foto, hoy: LocalDate): String = when (nombre) {
        "resumen_quincena" -> {
            val q = Quincena.de(fecha(a) ?: hoy)
            val r = f.resumen(hoy, q)
            buildJsonObject {
                put("quincena", "${q.inicio} a ${q.fin}")
                put("ingreso", p(r.ingreso)); put("ingresos_extra", p(r.ingresosExtra))
                put("apartado", p(r.apartado)); put("gastado", p(r.gastado)); put("disponible", p(r.disponible))
                put("gastos_sin_clasificar", r.sinCategoria)
                putJsonArray("categorias") {
                    r.categorias.filter { it.gastadoCentavos != 0L || it.categoria.topeCentavos != null }.forEach { c ->
                        add(buildJsonObject {
                            put("id", c.categoria.id); put("nombre", c.categoria.nombre); put("gastado", p(c.gastadoCentavos))
                            c.categoria.topeCentavos?.let { put("tope", p(it)) }
                        })
                    }
                }
                putJsonArray("compromisos") {
                    f.compromisos(hoy, q).forEach { c ->
                        add(buildJsonObject {
                            put("clave", c.clave); put("tipo", c.tipo.name.lowercase()); put("titulo", c.titulo)
                            put("monto", p(c.monto)); put("falta", p(c.falta)); put("vence", c.vence.toString()); put("hecho", c.hecho)
                        })
                    }
                }
                Cierres.pendiente(f, hoy)?.takeIf { q.contiene(hoy) }?.let { c ->
                    putJsonObject("cierre_pendiente") {
                        put("sobrante", p(c.sobrante)); put("a_tarjeta", p(c.aTarjeta))
                        c.aMeta?.let { put("a_meta", "${c.nombreMeta}: ${p(it.second)}") }
                    }
                }
            }.toString()
        }
        "buscar_movimientos" -> {
            val desde = fecha(a, "desde")
            val hasta = fecha(a, "hasta")
            val texto = a.texto("texto")?.let(::normalizar)
            val cat = a.texto("categoria_id")
            val tipo = a.texto("tipo")
            val borrados = a.bool("borrados") == true
            val max = (a.entero("max") ?: 30).coerceIn(1, 100)
            val lista = f.transacciones.asSequence()
                .filter { it.borrado == borrados }
                .filter { t -> desde == null || !LocalDate.parse(t.fecha).isBefore(desde) }
                .filter { t -> hasta == null || !LocalDate.parse(t.fecha).isAfter(hasta) }
                .filter { t -> texto == null || listOf(t.comercio, t.alias, t.nota).any { normalizar(it).contains(texto) } }
                .filter { t -> cat == null || t.categoriaId == cat || Calculos.repartir(t).any { it.first == cat } }
                .filter { t -> tipo == null || t.tipo == tipo || (tipo == "gasto" && Calculos.esGasto(t)) }
                .sortedByDescending { it.fecha }
                .toList()
            buildJsonObject {
                put("total_encontrados", lista.size)
                put("suma_en_pesos", p(lista.filter { it.duplicadoDe == null }.sumOf { Calculos.enPesosDop(it, f.presupuesto.tasaUsdDop) }))
                put("movimientos", JsonArray(lista.take(max).map { mov(it, f) }))
            }.toString()
        }
        "categorias" -> {
            val r = f.resumen(hoy)
            JsonArray(f.categorias.filter { !it.borrado }.map { c ->
                buildJsonObject {
                    put("id", c.id); put("nombre", c.nombre)
                    c.topeCentavos?.let { put("tope", p(it)) }
                    put("gastado_quincena", p(r.categorias.firstOrNull { it.categoria.id == c.id }?.gastadoCentavos ?: 0L))
                }
            }).toString()
        }
        "metas" -> JsonArray(Calculos.metas(f.metas, f.aportes, f.presupuesto, hoy).map { e ->
            buildJsonObject {
                put("id", e.meta.id); put("nombre", e.meta.nombre); put("meta", p(e.meta.metaCentavos))
                put("ahorrado", p(e.ahorrado)); put("aporte_mensual", p(e.meta.aporteMensualCentavos))
                put("porcentaje", (e.porcentaje * 100).roundToLong() / 100.0)
                e.fechaEstimada?.let { put("fecha_estimada", it.toString()) }
            }
        }).toString()
        "pagos_fijos" -> JsonArray(f.pagos.map { pf ->
            buildJsonObject { put("id", pf.id); put("nombre", pf.nombre); put("monto", p(pf.montoCentavos)); put("dia", pf.dia); put("comercio", pf.comercio) }
        }).toString()
        "historial" -> JsonArray(
            Analisis.historial(f.transacciones, Quincena.de(hoy), f.presupuesto, (a.entero("quincenas") ?: 6).coerceIn(1, 24)).map {
                buildJsonObject { put("quincena", "${it.quincena.inicio} a ${it.quincena.fin}"); put("gastado", p(it.gastado)); put("ingreso", p(it.ingreso)) }
            },
        ).toString()
        "tarjeta" -> {
            val t = Calculos.tarjeta(f.cortes, f.transacciones, f.presupuesto)
            buildJsonObject {
                t.balanceCorte?.let { put(if (t.ajustado != null) "balance_segun_banco" else "balance_al_corte", p(it)) }
                t.ajustado?.let { put("fecha_balance_segun_banco", it.toString()) }
                put("comprado_desde_entonces", p(t.consumidoDesdeCorte))
                t.fechaLimite?.let { put("fecha_limite", it.toString()) }
                put("pagado_desde_entonces", p(t.pagadoDesdeCorte))
                t.balanceEstimado?.let { put("balance_estimado", p(it)) }
                t.mesesRestantes?.let { put("meses_para_salir", it) }
                put("pago_mensual_previsto", p(f.presupuesto.pagoTarjetaMensual))
            }.toString()
        }
        "presupuesto" -> buildJsonObject {
            val pr = f.presupuesto
            put("ingreso_quincena_15", p(pr.ingreso15)); put("ingreso_quincena_30", p(pr.ingreso30))
            put("pago_tarjeta_mensual", p(pr.pagoTarjetaMensual)); put("tasa_usd_dop", pr.tasaUsdDop)
            put("tasa_tarjeta_anual", pr.tasaTarjetaAnual); put("arrastre_sobrantes", pr.arrastre)
        }.toString()
        "consejos" -> JsonArray(Consejos.todos(f, hoy).map { buildJsonObject { put("tema", it.tema); put("texto", it.texto) } }).toString()
        "analisis" -> {
            val q = Quincena.de(fecha(a) ?: hoy)
            val tasa = f.presupuesto.tasaUsdDop
            buildJsonObject {
                put("top_comercios", JsonArray(Analisis.topComercios(f.transacciones, q, tasa).map { buildJsonObject { put("comercio", it.nombre); put("total", p(it.total)); put("veces", it.veces) } }))
                put("recurrentes", JsonArray(Analisis.recurrentes(f.transacciones, tasa, hoy).map { buildJsonObject { put("comercio", it.comercio); put("monto", p(it.montoTipico)); put("proxima", it.proxima.toString()) } }))
                put("cambios_por_categoria", JsonArray(Analisis.comparacion(f.categorias, f.transacciones, q, tasa).map { buildJsonObject { put("categoria", it.categoria.nombre); put("actual", p(it.actual)); put("anterior", p(it.anterior)) } }))
            }.toString()
        }
        "efecto_de_gasto" -> {
            val l = f.limite(hoy)
            val monto = a.pesos("monto") ?: 0L
            if (!l.activo) "No hay ingresos configurados: no se puede calcular el límite."
            else buildJsonObject {
                put("limite_hoy", p(l.limiteHoy)); put("queda_hoy", p(l.quedaHoy))
                put("efecto", Limite.efecto(l, monto))
                put("libre_hasta_el_cobro", p(l.libre)); put("dias_restantes", l.diasRestantes)
            }.toString()
        }
        "mascota" -> {
            val nacio = Mascota.nacimiento(f.config)
            if (nacio == null) "Todavía no ha nacido."
            else {
                val m = Mascota.calcular(f, nacio, hoy, f.config[Mascota.CLAVE_NOMBRE].orEmpty())
                buildJsonObject {
                    put("nombre", m.nombre); put("etapa", m.etapa.titulo); put("nivel", m.nivel); put("xp", m.xp)
                    put("hambre_0_100", m.hambre); put("animo", m.animo.name.lowercase())
                    val g = Guia.de(m, f.limite(hoy), f.compromisos(hoy))
                    put("racha_dias", m.racha); put("que_hacer_hoy", g.hoy); g.ahorro?.let { put("ahorro", it) }
                    put("xp_para_subir_de_nivel", g.faltaXp); put("como_subir", JsonArray(g.caminos.map { JsonPrimitive(it) }))
                    put("ultimos_eventos", JsonArray(m.eventos.takeLast(8).map { JsonPrimitive("${it.fecha}: ${it.texto}") }))
                }.toString()
            }
        }
        else -> "Herramienta desconocida: $nombre"
    }

    /** Lo que la IA necesita saber siempre, en pocas líneas (lo demás lo pide con herramientas). */
    fun contexto(f: Foto, hoy: LocalDate): String {
        val q = Quincena.de(hoy)
        val l = f.limite(hoy)
        val r = f.resumen(hoy, q)
        return buildString {
            append("Hoy es $hoy (${hoy.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.forLanguageTag("es"))}). ")
            append("Quincena del ${q.inicio} al ${q.fin}; próximo cobro el ${q.fin.plusDays(1)}.\n")
            if (l.activo) {
                append("Límite de hoy: ${p(l.limiteHoy)}, gastado hoy ${p(l.gastadoHoy)}, queda ${p(l.quedaHoy)}. ")
                append("Libre hasta el cobro: ${p(l.libre)} en ${l.diasRestantes} días. Racha dentro del límite: ${l.racha} días.\n")
            } else {
                append("No hay ingresos configurados: no hay límite diario.\n")
            }
            append("Quincena: entró ${p(r.ingreso + r.ingresosExtra)}, apartado ${p(r.apartado)}, gastado ${p(r.gastado)}, disponible ${p(r.disponible)}.")
        }
    }
}

// ---------- Lectura de argumentos ----------

internal fun JsonObject.texto(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
internal fun JsonObject.bool(k: String): Boolean? = (this[k] as? JsonPrimitive)?.let { it.booleanOrNull ?: it.contentOrNull?.toBooleanStrictOrNull() }
internal fun JsonObject.entero(k: String): Int? = (this[k] as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.toDoubleOrNull()?.toInt() }
internal fun JsonObject.numero(k: String): Double? = (this[k] as? JsonPrimitive)?.let { it.doubleOrNull ?: it.contentOrNull?.replace(",", "")?.toDoubleOrNull() }
/** Un monto en pesos a centavos. */
internal fun JsonObject.pesos(k: String): Long? = numero(k)?.let { (it * 100).roundToLong() }
internal fun JsonObject.lista(k: String): List<JsonObject> = (this[k] as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()

/** Los argumentos que manda la IA (texto JSON); si no se entienden, vacíos. */
fun argumentos(texto: String): JsonObject =
    runCatching { kotlinx.serialization.json.Json.parseToJsonElement(texto.ifBlank { "{}" }).jsonObject }.getOrDefault(JsonObject(emptyMap()))
