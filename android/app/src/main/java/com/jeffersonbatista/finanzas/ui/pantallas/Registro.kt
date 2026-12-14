package com.jeffersonbatista.finanzas.ui.pantallas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jeffersonbatista.finanzas.data.local.Categoria
import com.jeffersonbatista.finanzas.data.local.Transaccion
import com.jeffersonbatista.finanzas.dominio.EstadoLimite
import com.jeffersonbatista.finanzas.dominio.Limite
import com.jeffersonbatista.finanzas.dominio.aCentavos
import com.jeffersonbatista.finanzas.dominio.centavosEnPesos
import com.jeffersonbatista.finanzas.ui.tema.ColoresNivel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private val TIPOS = listOf("gasto" to "Gasto", "ingreso" to "Ingreso", "reembolso" to "Reembolso", "pago_tarjeta" to "Pago tarjeta")

/** Registro rápido de un gasto, un reembolso o un pago a la tarjeta. */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun DialogoRegistro(
    cats: List<Categoria>,
    cerrar: () -> Unit,
    /** Para avisar cómo queda el día; null si no hay límite. */
    limite: EstadoLimite? = null,
    /** El movimiento que se corrige; null si es nuevo. */
    inicial: Transaccion? = null,
    guardar: (tipo: String, monto: Long, fecha: LocalDate, comercio: String, categoriaId: String?, nota: String) -> Unit,
) {
    var tipo by rememberSaveable { mutableStateOf(inicial?.tipo ?: "gasto") }
    var monto by rememberSaveable { mutableStateOf(centavosEnPesos(inicial?.montoCentavos)) }
    var comercio by rememberSaveable { mutableStateOf(inicial?.comercio.orEmpty()) }
    var categoria by rememberSaveable { mutableStateOf(inicial?.categoriaId) }
    var nota by rememberSaveable { mutableStateOf(inicial?.nota.orEmpty()) }
    var fecha by rememberSaveable { mutableStateOf(inicial?.let { LocalDate.parse(it.fecha) } ?: LocalDate.now()) }
    var elegirFecha by remember { mutableStateOf(false) }
    val centavos = aCentavos(monto)
    val valido = centavos != null && centavos > 0 && (tipo == "pago_tarjeta" || comercio.isNotBlank())

    DialogoApp(
        onDismissRequest = cerrar,
        title = { Text(if (inicial == null) "Anotar" else "Corregir") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Chips que bajan de línea si no caben: nada de palabras partidas en pantallas angostas
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TIPOS.forEach { (clave, nombre) ->
                        androidx.compose.material3.FilterChip(
                            selected = tipo == clave,
                            onClick = { tipo = clave },
                            label = { Text(nombre, maxLines = 1) },
                        )
                    }
                }
                CampoMonto(monto, { monto = it })
                if (inicial == null && tipo == "gasto" && fecha == LocalDate.now() && centavos != null && centavos > 0 && limite?.activo == true) {
                    Text(
                        Limite.efecto(limite, centavos),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (limite.quedaHoy < centavos) ColoresNivel.excedido else ColoresNivel.ok,
                    )
                }
                if (tipo != "pago_tarjeta") {
                    OutlinedTextField(
                        comercio, { comercio = it },
                        label = { Text(when (tipo) { "reembolso" -> "De quién (ej. Viamar)"; "ingreso" -> "De dónde (ej. venta, trabajo extra)"; else -> "Comercio" }) },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    if (tipo != "ingreso") {
                        Text("Categoría (opcional: se adivina por el comercio)", style = MaterialTheme.typography.labelMedium)
                        SelectorCategoria(cats, categoria) { categoria = if (categoria == it) null else it }
                    } else {
                        Text(
                            "Suma a tu disponible de esta quincena. Los depósitos y transferencias que avisa el banco llegan solos.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                OutlinedButton(onClick = { elegirFecha = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Fecha: ${fechaLarga(fecha)}")
                }
                OutlinedTextField(nota, { nota = it }, label = { Text("Nota") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = valido, onClick = {
                guardar(tipo, centavos!!, fecha, if (tipo == "pago_tarjeta") "Pago tarjeta de crédito" else comercio, categoria.takeIf { tipo != "ingreso" }, nota)
                cerrar()
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
    )

    if (elegirFecha) {
        val estado = rememberDatePickerState(
            initialSelectedDateMillis = fecha.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { elegirFecha = false },
            confirmButton = {
                TextButton(onClick = {
                    estado.selectedDateMillis?.let { fecha = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    elegirFecha = false
                }) { Text("Aceptar") }
            },
        ) { DatePicker(estado) }
    }
}
