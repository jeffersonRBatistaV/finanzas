package com.jeffersonbatista.finanzas.ui.tema

import androidx.compose.material.icons.filled.Sell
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
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Payments
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/** Color por categoría, para reconocerla de un vistazo en listas y topes. */
fun colorDeCategoria(id: String?): Color = when (id) {
    "combustible" -> Color(0xFFB5543F)
    "comida" -> Color(0xFFB47B12)
    "transporte" -> Color(0xFF2E6F9E)
    "compras" -> Color(0xFF7A4E8C)
    "digitales" -> Color(0xFF3F7F70)
    "vehiculo" -> Color(0xFF8C6A4F)
    null, "otros" -> Color(0xFF4E6172)
    else -> NUEVAS[id.hashCode().mod(NUEVAS.size)]
}

/** Para las categorías que creas tú: siempre el mismo color para la misma. */
private val NUEVAS = listOf(Color(0xFFA8486B), Color(0xFF6B7A2A), Color(0xFF3D6FB0), Color(0xFF9A5B2B), Color(0xFF2B7E87))

/** Ícono por categoría (las del plan); las nuevas usan uno genérico. */
fun iconoCategoria(id: String?): ImageVector = when (id) {
    "combustible" -> Icons.Filled.LocalGasStation
    "comida" -> Icons.Filled.Restaurant
    "transporte" -> Icons.Filled.DirectionsCar
    "compras" -> Icons.Filled.ShoppingCart
    "digitales" -> Icons.Filled.Subscriptions
    "vehiculo" -> Icons.Filled.Build
    null, "otros" -> Icons.Filled.Category
    else -> Icons.Filled.Sell
}

fun iconoTipo(tipo: String, categoriaId: String?): ImageVector = when (tipo) {
    "pago_tarjeta", "consumo_credito" -> Icons.Filled.CreditCard
    "reembolso" -> Icons.AutoMirrored.Filled.Undo
    "ingreso" -> Icons.Filled.Payments
    "ahorro" -> Icons.Filled.Savings
    else -> iconoCategoria(categoriaId)
}
