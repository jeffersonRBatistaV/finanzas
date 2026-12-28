package com.jeffersonbatista.finanzas.ui.pantallas

import androidx.compose.material3.Button
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.jeffersonbatista.finanzas.dominio.Calculadora
import com.jeffersonbatista.finanzas.dominio.aCentavos
import com.jeffersonbatista.finanzas.dominio.centavosEnPesos
import com.jeffersonbatista.finanzas.dominio.pesos
import com.jeffersonbatista.finanzas.ui.tema.Pista
import kotlin.math.roundToLong

/**
 * Un monto con barra: se arrastra en pasos de [paso] y, tocando la cifra, se escribe exacta.
 * El final de la barra crece si escribes un monto mayor. Con [cero] el 0 se muestra con ese texto.
 */
@Composable
fun BarraMonto(
    etiqueta: String,
    valor: Long,
    alCambiar: (Long) -> Unit,
    base: Long = 100_000_00,
    paso: Long = 500_00,
    cero: String? = null,
    detalle: String? = null,
    cambiado: Boolean = false,
) {
    var tope by remember { mutableStateOf(Calculadora.maximo(valor, base, paso)) }
    var escribiendo by remember { mutableStateOf(false) }
    if (valor > tope) tope = Calculadora.maximo(valor, base, paso)
    Encabezado(etiqueta, if (valor == 0L && cero != null) cero else pesos(valor, compacto = true), detalle, cambiado) { escribiendo = true }
    Slider(
        value = valor.toFloat().coerceAtMost(tope.toFloat()),
        onValueChange = { alCambiar(Calculadora.redondear(it, paso).coerceIn(0L, tope)) },
        valueRange = 0f..tope.toFloat(),
        colors = SliderDefaults.colors(inactiveTrackColor = Pista),
    )
    if (escribiendo) {
        var texto by remember { mutableStateOf(centavosEnPesos(valor.takeIf { it > 0L })) }
        val c = if (texto.isBlank()) 0L else aCentavos(texto)
        DialogoApp(
            onDismissRequest = { escribiendo = false },
            title = { Text(etiqueta) },
            text = { CampoMonto(texto, { texto = it }) },
            confirmButton = {
                Button(enabled = c != null, onClick = { alCambiar(c!!); escribiendo = false }) { Text("Listo") }
            },
            dismissButton = { TextButton(onClick = { escribiendo = false }) { Text("Cancelar") } },
        )
    }
}

/** Un número con decimales (porcentaje, tasa) con barra y escritura exacta. */
@Composable
fun BarraNumero(
    etiqueta: String,
    valor: Double,
    alCambiar: (Double) -> Unit,
    rango: ClosedFloatingPointRange<Double>,
    paso: Double,
    formato: (Double) -> String,
    detalle: String? = null,
    cambiado: Boolean = false,
) {
    var escribiendo by remember { mutableStateOf(false) }
    fun redondo(v: Double) = ((v / paso).roundToLong() * paso).let { Math.round(it * 100) / 100.0 }
    Encabezado(etiqueta, formato(valor), detalle, cambiado) { escribiendo = true }
    Slider(
        value = valor.coerceIn(rango).toFloat(),
        onValueChange = { alCambiar(redondo(it.toDouble()).coerceIn(rango)) },
        valueRange = rango.start.toFloat()..rango.endInclusive.toFloat(),
        colors = SliderDefaults.colors(inactiveTrackColor = Pista),
    )
    if (escribiendo) {
        var texto by remember { mutableStateOf(if (valor == 0.0) "" else valor.toString().removeSuffix(".0")) }
        val v = if (texto.isBlank()) 0.0 else texto.trim().replace(',', '.').toDoubleOrNull()
        val valido = v != null && v >= 0.0
        DialogoApp(
            onDismissRequest = { escribiendo = false },
            title = { Text(etiqueta) },
            text = {
                OutlinedTextField(
                    texto, { texto = it }, singleLine = true, isError = !valido,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(enabled = valido, onClick = { alCambiar(v!!); escribiendo = false }) { Text("Listo") }
            },
            dismissButton = { TextButton(onClick = { escribiendo = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun Encabezado(etiqueta: String, valor: String, detalle: String?, cambiado: Boolean, tocar: () -> Unit) {
    // Toda la fila abre el cuadro para escribir la cifra exacta
    Row(Modifier.fillMaxWidth().clickable(onClick = tocar), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(etiqueta, style = MaterialTheme.typography.bodyLarge)
            if (detalle != null) {
                Text(detalle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            valor,
            Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (cambiado) FontWeight.Bold else FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            textDecoration = TextDecoration.Underline,
        )
    }
}
