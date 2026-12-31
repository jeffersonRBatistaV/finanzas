package com.jeffersonbatista.finanzas.chat

import com.jeffersonbatista.finanzas.data.local.Transaccion
import com.jeffersonbatista.finanzas.dominio.Calculos
import com.jeffersonbatista.finanzas.dominio.Cierres
import com.jeffersonbatista.finanzas.dominio.Compromisos
import com.jeffersonbatista.finanzas.dominio.Foto
import com.jeffersonbatista.finanzas.dominio.Presupuesto
import com.jeffersonbatista.finanzas.dominio.Quincena
import kotlinx.serialization.json.JsonObject
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.util.Locale

/** Resultado de revisar lo que la IA quiere hacer: el texto para la tarjeta o por qué no se puede. */
sealed interface Revision {
    data class Valida(val descripcion: String) : Revision
    data class Invalida(val motivo: String) : Revision
}

/**
 * Revisa las acciones que propone la IA contra tus datos, sin tocar nada. Si algo no cuadra
 * (un id que no existe, un monto vacío), se le devuelve el motivo a la IA para que lo corrija.
 */
object Acciones {
    private val FORMATO = DecimalFormat("#,##0.##", DecimalFormatSymbols(Locale.US))

    /** Montos siempre visibles en la tarjeta: estás confirmando qué se va a hacer. */
    fun rd(centavos: Long, moneda: String = "DOP") = (if (moneda == "USD") "US$" else "RD$") + FORMATO.format(centavos / 100.0)

    private val TIPOS = mapOf("gasto" to "gasto", "ingreso" to "ingreso", "reembolso" to "reembolso", "pago_tarjeta" to "pago de tarjeta")
    const val MAX_NOMBRE_MASCOTA = 20

    fun revisar(nombre: String, a: JsonObject, f: Foto, hoy: LocalDate): Revision {
        fun mal(m: String) = Revision.Invalida(m)
        fun ok(d: String) = Revision.Valida(d)
        fun movimiento(): Transaccion? = a.texto("id")?.let { id -> f.transacciones.firstOrNull { it.id == id } }
        fun categoria(id: String?) = id?.let { c -> f.categorias.firstOrNull { it.id == c && !it.borrado } }
        fun fechaDe(clave: String = "fecha"): LocalDate? = a.texto(clave)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val dia = { d: LocalDate -> if (d == hoy) "hoy" else d.toString() }

        return when (nombre) {
            "anotar_movimiento" -> {
                val tipo = a.texto("tipo")?.takeIf { it in TIPOS } ?: return mal("tipo inválido")
                val monto = a.pesos("monto")?.takeIf { it > 0 } ?: return mal("el monto debe ser mayor que 0")
                val comercio = a.texto("comercio") ?: return mal("falta el comercio")
                if (a.texto("fecha") != null && fechaDe() == null) return mal("fecha inválida, usa AAAA-MM-DD")
                val fecha = fechaDe() ?: hoy
                if (fecha.isAfter(hoy)) return mal("la fecha no puede ser futura")
                val catId = a.texto("categoria_id")
                if (catId != null && categoria(catId) == null) return mal("no existe la categoría $catId")
                val moneda = if (a.texto("moneda") == "USD") "USD" else "DOP"
                ok("Anotar ${TIPOS[tipo]} de ${rd(monto, moneda)} en $comercio, ${dia(fecha)}" + (categoria(catId)?.let { " (${it.nombre})" } ?: ""))
            }
            "corregir_movimiento" -> {
                val t = movimiento() ?: return mal("no existe ese movimiento")
                val cambios = mutableListOf<String>()
                val delBanco = t.fuente != "manual"
                val tocaDatos = listOf("tipo", "monto", "fecha", "comercio").filter { a.texto(it) != null }
                if (delBanco && tocaDatos.isNotEmpty()) return mal("es un movimiento del banco: solo se puede cambiar categoría y nota (no ${tocaDatos.joinToString()})")
                a.texto("tipo")?.let { if (it !in TIPOS) return mal("tipo inválido"); cambios += "tipo a ${TIPOS[it]}" }
                a.texto("monto")?.let { val m = a.pesos("monto")?.takeIf { it > 0 } ?: return mal("monto inválido"); cambios += "monto a ${rd(m, t.moneda)}" }
                a.texto("fecha")?.let { val d = fechaDe() ?: return mal("fecha inválida"); if (d.isAfter(hoy)) return mal("la fecha no puede ser futura"); cambios += "fecha a $d" }
                a.texto("comercio")?.let { cambios += "comercio a $it" }
                a.texto("categoria_id")?.let { val c = categoria(it) ?: return mal("no existe la categoría $it"); cambios += "categoría a ${c.nombre}" }
                a.texto("nota")?.let { cambios += "nota a \"$it\"" }
                if (cambios.isEmpty()) return mal("no hay nada que cambiar")
                ok("Corregir ${t.alias.ifBlank { t.comercio }} del ${t.fecha} (${rd(t.montoCentavos, t.moneda)}): ${cambios.joinToString()}")
            }
            "cambiar_categoria" -> {
                val t = movimiento() ?: return mal("no existe ese movimiento")
                val c = categoria(a.texto("categoria_id")) ?: return mal("no existe esa categoría")
                ok("Pasar ${t.alias.ifBlank { t.comercio }} del ${t.fecha} (${rd(t.montoCentavos, t.moneda)}) a ${c.nombre}")
            }
            "dividir_movimiento" -> {
                val t = movimiento() ?: return mal("no existe ese movimiento")
                if (!Calculos.esGasto(t)) return mal("solo se dividen gastos")
                val partes = a.lista("partes")
                if (partes.size < 2) return mal("hacen falta al menos 2 partes")
                val textos = partes.map { pa ->
                    val c = categoria(pa.texto("categoria_id")) ?: return mal("no existe la categoría ${pa.texto("categoria_id")}")
                    val m = pa.pesos("monto")?.takeIf { it > 0 } ?: return mal("cada parte necesita un monto mayor que 0")
                    "${c.nombre} ${rd(m, t.moneda)}"
                }
                val suma = partes.sumOf { it.pesos("monto") ?: 0L }
                if (suma != t.montoCentavos) return mal("las partes suman ${rd(suma)} y el gasto es de ${rd(t.montoCentavos)}")
                ok("Dividir ${t.alias.ifBlank { t.comercio }} del ${t.fecha}: ${textos.joinToString()}")
            }
            "borrar_movimiento" -> {
                val t = movimiento()?.takeIf { !it.borrado } ?: return mal("no existe ese movimiento o ya está en la papelera")
                ok("Mandar a la papelera ${t.alias.ifBlank { t.comercio }} del ${t.fecha} (${rd(t.montoCentavos, t.moneda)})")
            }
            "restaurar_movimiento" -> {
                val t = movimiento()?.takeIf { it.borrado } ?: return mal("ese movimiento no está en la papelera")
                ok("Recuperar ${t.alias.ifBlank { t.comercio }} del ${t.fecha} (${rd(t.montoCentavos, t.moneda)})")
            }
            "crear_categoria" -> {
                val n = a.texto("nombre") ?: return mal("falta el nombre")
                if (f.categorias.any { !it.borrado && it.nombre.equals(n, ignoreCase = true) }) return mal("ya existe una categoría con ese nombre")
                val tope = a.pesos("tope")?.takeIf { it > 0 }
                ok("Crear la categoría $n" + (tope?.let { " con tope de ${rd(it)}" } ?: "") + (a.texto("comercios")?.let { " para: $it" } ?: ""))
            }
            "editar_categoria" -> {
                val c = categoria(a.texto("id")) ?: return mal("no existe esa categoría")
                val cambios = listOfNotNull(
                    a.texto("nombre")?.let { "nombre a $it" },
                    a.pesos("tope")?.let { if (it <= 0) "sin tope" else "tope a ${rd(it)}" },
                )
                if (cambios.isEmpty()) return mal("no hay nada que cambiar")
                ok("Cambiar ${c.nombre}: ${cambios.joinToString()}")
            }
            "borrar_categoria" -> {
                val c = categoria(a.texto("id")) ?: return mal("no existe esa categoría")
                if (c.id == "otros") return mal("Otros no se puede borrar")
                ok("Borrar la categoría ${c.nombre} (sus gastos pasan a Otros)")
            }
            "guardar_pago_fijo" -> {
                val n = a.texto("nombre") ?: return mal("falta el nombre")
                val m = a.pesos("monto")?.takeIf { it > 0 } ?: return mal("el monto debe ser mayor que 0")
                val d = a.entero("dia")?.takeIf { it in 1..31 } ?: return mal("el día debe ser de 1 a 31")
                val id = a.texto("id")
                if (id != null && f.pagos.none { it.id == id }) return mal("no existe el pago fijo $id")
                ok((if (id == null) "Agregar" else "Cambiar") + " el pago fijo $n: ${rd(m)} el día $d de cada mes")
            }
            "quitar_pago_fijo" -> {
                val pf = f.pagos.firstOrNull { it.id == a.texto("id") } ?: return mal("no existe ese pago fijo")
                ok("Quitar el pago fijo ${pf.nombre} (${rd(pf.montoCentavos)})")
            }
            "guardar_meta" -> {
                val n = a.texto("nombre") ?: return mal("falta el nombre")
                val meta = a.pesos("meta")?.takeIf { it > 0 } ?: return mal("la meta debe ser mayor que 0")
                val aporte = a.pesos("aporte_mensual")?.takeIf { it >= 0 } ?: return mal("falta el aporte mensual")
                val id = a.texto("id")
                if (id != null && f.metas.none { it.id == id && !it.borrado }) return mal("no existe la meta $id")
                ok((if (id == null) "Crear" else "Cambiar") + " la meta $n: ${rd(meta)}, aportando ${rd(aporte)} al mes")
            }
            "borrar_meta" -> {
                val m = f.metas.firstOrNull { it.id == a.texto("id") && !it.borrado } ?: return mal("no existe esa meta")
                ok("Borrar la meta ${m.nombre}")
            }
            "aportar_ahorro" -> {
                val monto = a.pesos("monto")?.takeIf { it > 0 } ?: return mal("el monto debe ser mayor que 0")
                val metaId = a.texto("meta_id") ?: com.jeffersonbatista.finanzas.data.local.META_EMERGENCIA
                val meta = f.metas.firstOrNull { it.id == metaId && !it.borrado } ?: return mal("no existe la meta $metaId")
                val fecha = fechaDe() ?: hoy
                ok("Apartar ${rd(monto)} para ${meta.nombre}, ${dia(fecha)}")
            }
            "responder_compromiso" -> {
                val clave = a.texto("clave") ?: return mal("falta la clave")
                val q = Quincena.de(hoy)
                val c = (f.compromisos(hoy, q) + f.compromisos(hoy, q.anterior())).firstOrNull { it.clave == clave }
                    ?: return mal("no existe el compromiso $clave")
                when (a.texto("respuesta")) {
                    "hecho" -> if (c.hecho) mal("ese compromiso ya está hecho") else ok("Marcar hecho: ${c.titulo} (${rd(c.falta)})")
                    "posponer" -> {
                        val r = Compromisos.leerRespuesta(f.config, clave)
                        if (r.pospuesto >= Compromisos.MAX_POSPONER) mal("ya se pospuso ${Compromisos.MAX_POSPONER} veces: hay que hacerlo o decir por qué no")
                        else ok("Posponer: ${c.titulo}")
                    }
                    "no_pude" -> {
                        val razon = a.texto("razon")
                        if (razon == null || razon.length < Compromisos.RAZON_MINIMA) mal("la razón debe tener al menos ${Compromisos.RAZON_MINIMA} letras")
                        else ok("No se pudo ${c.titulo.lowercase()}: \"$razon\"")
                    }
                    else -> mal("respuesta inválida")
                }
            }
            "cerrar_quincena" -> {
                val c = Cierres.pendiente(f, hoy) ?: return mal("no hay cierre de quincena pendiente")
                when (a.texto("respuesta")) {
                    "mover" -> if (!c.pideMover) mal("no hay nada que mover") else ok(
                        "Cerrar la quincena moviendo lo que sobró: " + listOfNotNull(
                            c.aTarjeta.takeIf { it > 0 }?.let { "${rd(it)} a la tarjeta" },
                            c.aMeta?.let { "${rd(it.second)} a ${c.nombreMeta}" },
                        ).joinToString(" y "),
                    )
                    "dejar" -> ok("Cerrar la quincena sin mover nada")
                    else -> mal("respuesta inválida")
                }
            }
            "cambiar_presupuesto" -> {
                val clave = a.texto("clave") ?: return mal("falta la clave")
                val valor = a.texto("valor") ?: return mal("falta el valor")
                when {
                    clave == "arrastre_sobrantes" -> if (valor !in setOf("1", "0")) mal("usa 1 o 0") else ok(if (valor == "1") "Pasar los sobrantes a la quincena siguiente" else "No pasar los sobrantes a la quincena siguiente")
                    clave !in Presupuesto.CLAVES -> mal("clave inválida")
                    valor.replace(",", "").toDoubleOrNull()?.takeIf { it >= 0 } == null -> mal("el valor debe ser un número")
                    else -> ok("Cambiar ${Presupuesto.CLAVES.getValue(clave).lowercase()} a ${valor.replace(",", "")}")
                }
            }
            "ocultar_montos" -> ok(if (a.bool("ocultar") == true) "Ocultar los montos" else "Mostrar los montos")
            "sincronizar" -> ok("Sincronizar con el servidor")
            "nombrar_mascota" -> {
                val n = a.texto("nombre")?.take(MAX_NOMBRE_MASCOTA) ?: return mal("falta el nombre")
                ok("Llamar a la mascota $n")
            }
            else -> mal("no existe la acción $nombre")
        }
    }
}
