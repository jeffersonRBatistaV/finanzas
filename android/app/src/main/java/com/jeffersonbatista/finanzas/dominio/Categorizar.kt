package com.jeffersonbatista.finanzas.dominio

const val CATEGORIA_POR_DEFECTO = "otros"

data class ReglaComercio(val patron: String, val categoriaId: String)

/** El patrón debe aparecer al inicio de una palabra del comercio ("ISL" sí en "ISLA", no en "MISLA"). */
fun coincide(patron: String, comercioNormalizado: String): Boolean {
    val p = normalizar(patron)
    if (p.isEmpty()) return false
    return Regex("(?:^|\\s)${Regex.escape(p)}").containsMatchIn(comercioNormalizado)
}

/** Devuelve el id de la categoría. Gana la regla más larga (más específica). */
fun categorizar(comercio: String, reglas: List<ReglaComercio>, alias: String = ""): String {
    val textos = listOf(normalizar(comercio), normalizar(alias)).filter { it.isNotEmpty() }
    return reglas
        .filter { r -> textos.any { coincide(r.patron, it) } }
        .maxByOrNull { normalizar(it.patron).length }
        ?.categoriaId ?: CATEGORIA_POR_DEFECTO
}
