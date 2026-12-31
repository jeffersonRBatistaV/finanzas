package com.jeffersonbatista.finanzas.data

import com.jeffersonbatista.finanzas.data.local.Categoria
import com.jeffersonbatista.finanzas.data.local.Regla
import com.jeffersonbatista.finanzas.dominio.normalizar

/**
 * Categorías y reglas de fábrica, iguales a las del servidor, para usar la app
 * antes de la primera sincronización. Los ids de las categorías coinciden con el servidor;
 * las reglas usan ids "semilla-..." y se reemplazan al sincronizar.
 */
object Semilla {
    private data class Cat(val id: String, val nombre: String, val tope: Long?, val patrones: List<String>)

    private val CATEGORIAS = listOf(
        Cat("combustible", "Combustible", 4750,
            listOf("ESSO", "SHELL", "CREDIGAS", "SUNIX", "TEXACO", "ISL", "ESTACION DE SERVICIO", "GASOLINERA")),
        Cat("comida", "Comida y delivery", 1500,
            listOf("UBER EATS", "UBEREATS", "PEDIDOSYA", "LITTLE CAESARS", "RESTAURANT", "PANAD", "PIZZA",
                "BURGER", "KFC", "MCDONALD", "CAFE")),
        Cat("transporte", "Transporte", 500, listOf("UBER TRIP", "UBER RIDES", "DLO UBER", "UBER BV")),
        Cat("compras", "Compras", 5000,
            listOf("SUPERMERCADO", "SIRENA", "BRAVO", "NACIONAL", "JUMBO", "PLAZA LAMA", "OLE", "CARREFOUR")),
        Cat("digitales", "Servicios digitales", 500,
            listOf("NAMECHEAP", "DEEPSEE", "DEEPSEEK", "ANTHROPIC", "GOOGLE", "NETFLIX", "SPOTIFY")),
        Cat("vehiculo", "Vehículo", null, listOf("VIAMAR", "TALLER", "AUTO PARTS", "REPUESTOS")),
        Cat("otros", "Otros", 1000, emptyList()),
    )

    val categorias: List<Categoria> = CATEGORIAS.mapIndexed { i, c ->
        Categoria(c.id, c.nombre, c.tope?.times(100), i)
    }

    val reglas: List<Regla> = CATEGORIAS.flatMap { c ->
        c.patrones.map { p -> Regla("semilla-${normalizar(p).replace(' ', '-')}", p, c.id) }
    }
}
