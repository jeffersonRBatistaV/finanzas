package com.jeffersonbatista.finanzas.ui.tema

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Payments
import androidx.compose.ui.graphics.vector.ImageVector

/** Ícono por categoría (las del plan); las nuevas usan uno genérico. */
fun iconoCategoria(id: String?): ImageVector = when (id) {
    "combustible" -> Icons.Filled.LocalGasStation
    "comida" -> Icons.Filled.Restaurant
    "transporte" -> Icons.Filled.DirectionsCar
    "compras" -> Icons.Filled.ShoppingCart
    "digitales" -> Icons.Filled.Subscriptions
    "vehiculo" -> Icons.Filled.Build
    else -> Icons.Filled.Category
}

fun iconoTipo(tipo: String, categoriaId: String?): ImageVector = when (tipo) {
    "pago_tarjeta", "consumo_credito" -> Icons.Filled.CreditCard
    "reembolso" -> Icons.Filled.Undo
    "ingreso" -> Icons.Filled.Payments
    "ahorro" -> Icons.Filled.Savings
    else -> iconoCategoria(categoriaId)
}
