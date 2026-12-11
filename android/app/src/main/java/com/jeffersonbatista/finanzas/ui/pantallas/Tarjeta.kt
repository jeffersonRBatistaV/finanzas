package com.jeffersonbatista.finanzas.ui.pantallas

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.jeffersonbatista.finanzas.dominio.Presupuesto
import com.jeffersonbatista.finanzas.dominio.SalirTarjeta
import com.jeffersonbatista.finanzas.dominio.pesos
import com.jeffersonbatista.finanzas.ui.AppViewModel
import com.jeffersonbatista.finanzas.ui.tema.ColoresNivel
import com.jeffersonbatista.finanzas.ui.tema.Pista
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToLong

private val MES = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", ES)
private const val PASO = 500_00L

private fun meses(n: Int) = if (n == 1) "1 mes" else "$n meses"

/** Mueve el pago mensual y mira cuándo terminas de pagar la tarjeta. */
@Composable
fun TarjetaSalida(deuda: Long, p: Presupuesto, vm: AppViewModel) {
    var pago by remember(p.pagoTarjetaMensual) { mutableStateOf(p.pagoTarjetaMensual) }
    var poniendoTasa by remember { mutableStateOf(false) }
    val maximo = maxOf(minOf(deuda, p.pagoTarjetaMensual * 3), p.pagoTarjetaMensual, PASO * 2)
    val plan = SalirTarjeta.plan(deuda, pago, p.tasaTarjetaAnual)
    val actual = SalirTarjeta.plan(deuda, p.pagoTarjetaMensual, p.tasaTarjetaAnual)

    Tarjeta("Salir de la tarjeta") {
        Fila("Si pagas al mes", pesos(pago, compacto = true), destacado = true)
        Slider(
            value = pago.toFloat(),
            onValueChange = { pago = ((it / PASO).roundToLong() * PASO).coerceIn(PASO, maximo) },
            valueRange = PASO.toFloat()..maximo.toFloat(),
            colors = SliderDefaults.colors(inactiveTrackColor = Pista),
        )
        if (plan == null) {
            Text("Ese pago no cubre los intereses: la deuda no bajaría nunca.", style = MaterialTheme.typography.bodyMedium, color = ColoresNivel.excedido)
        } else {
            Fila("Terminas en", LocalDate.now().plusMonths(plan.meses.toLong()).format(MES))
            Fila("Son", meses(plan.meses))
            if (p.tasaTarjetaAnual > 0.0) Fila("Intereses que pagarás", pesos(plan.intereses, compacto = true))
            if (actual != null && pago != p.pagoTarjetaMensual) {
                val dif = actual.meses - plan.meses
                val ahorro = actual.intereses - plan.intereses
                val texto = when {
                    dif > 0 -> "Terminas ${meses(dif)} antes" + if (ahorro > 0L) " y te ahorras ${pesos(ahorro, compacto = true)} de intereses." else "."
                    dif < 0 -> "Terminas ${meses(-dif)} después."
                    else -> null
                }
                if (texto != null) {
                    Text(texto, style = MaterialTheme.typography.bodyMedium, color = if (dif > 0) ColoresNivel.ok else ColoresNivel.excedido)
                }
            }
        }
        if (pago != p.pagoTarjetaMensual && plan != null) {
            OutlinedButton(
                onClick = { vm.guardarConfig("pago_tarjeta_mensual", (pago / 100).toString()) }, modifier = Modifier.fillMaxWidth(),
            ) { Text("Pagar esto cada mes") }
        }
        Text(
            if (p.tasaTarjetaAnual > 0.0) "Con ${p.tasaTarjetaAnual} % de interés al año y sin usar más la tarjeta."
            else "Sin contar intereses y sin usar más la tarjeta.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = { poniendoTasa = true }) { Text(if (p.tasaTarjetaAnual > 0.0) "Cambiar el interés" else "Poner el interés anual") }
    }

    if (poniendoTasa) {
        var texto by remember { mutableStateOf(if (p.tasaTarjetaAnual > 0.0) p.tasaTarjetaAnual.toString() else "") }
        val tasa = texto.trim().replace(',', '.').toDoubleOrNull()
        val valida = texto.isBlank() || (tasa != null && tasa in 0.0..200.0)
        AlertDialog(
            onDismissRequest = { poniendoTasa = false },
            title = { Text("Interés anual de la tarjeta") },
            text = {
                OutlinedTextField(
                    texto, { texto = it }, label = { Text("Porcentaje") }, singleLine = true, isError = !valida,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    supportingText = { Text("Aparece en tu estado de cuenta. Déjalo vacío si no lo sabes.") },
                )
            },
            confirmButton = {
                TextButton(enabled = valida, onClick = { vm.guardarConfig("tasa_tarjeta_anual", (tasa ?: 0.0).toString()); poniendoTasa = false }) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { poniendoTasa = false }) { Text("Cancelar") } },
        )
    }
}
