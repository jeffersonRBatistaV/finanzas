package com.jeffersonbatista.finanzas.dominio

import com.jeffersonbatista.finanzas.data.local.Transaccion

/** Un comercio donde ya gastaste, para anotar otro gasto sin escribirlo. Sin categoría si nunca se clasificó: así se adivina. */
data class ComercioUsado(val nombre: String, val categoriaId: String?)

object Sugerencias {
    /** Los comercios de tus gastos, primero los más usados; en empate, el más reciente. */
    fun comercios(txs: List<Transaccion>): List<ComercioUsado> = txs
        .filter { !it.borrado && it.tipo == "gasto" && it.comercio.isNotBlank() }
        .groupBy { Analisis.claveComercio(it.comercio) }.values
        .sortedWith(compareByDescending<List<Transaccion>> { it.size }.thenByDescending { l -> l.maxOf { it.fecha } })
        .map { l -> l.maxBy { it.fecha }.let { ComercioUsado(nombreComercio(it.comercio), it.categoriaId.takeIf { c -> c != CATEGORIA_POR_DEFECTO }) } }

    /** Los que empalman con lo escrito; vacío si ya está escrito completo. */
    fun para(lista: List<ComercioUsado>, texto: String, n: Int = 5): List<ComercioUsado> {
        val t = normalizar(texto)
        if (t.isEmpty()) return lista.take(n)
        if (lista.any { normalizar(it.nombre) == t }) return emptyList()
        return lista.filter { normalizar(it.nombre).contains(t) }.sortedBy { !normalizar(it.nombre).startsWith(t) }.take(n)
    }
}
