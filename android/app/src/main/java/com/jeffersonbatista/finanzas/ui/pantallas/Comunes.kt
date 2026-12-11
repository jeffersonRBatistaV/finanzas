package com.jeffersonbatista.finanzas.ui.pantallas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.jeffersonbatista.finanzas.dominio.Quincena
import com.jeffersonbatista.finanzas.ui.tema.Bricolage
import com.jeffersonbatista.finanzas.ui.tema.vidrio
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

val ES: Locale = Locale.forLanguageTag("es-DO")
private val CORTA = DateTimeFormatter.ofPattern("d MMM", ES)
private val DIA_SEMANA = DateTimeFormatter.ofPattern("EEEE d", ES)
private val LARGA = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", ES)

fun fechaCorta(d: LocalDate): String = d.format(CORTA).replace(".", "")

/** "lunes 15" */
fun diaSemana(d: LocalDate): String = d.format(DIA_SEMANA)

/** "30 nov al 14 dic" */
fun rango(q: Quincena): String = "${fechaCorta(q.inicio)} al ${fechaCorta(q.fin)}"

fun fechaLarga(d: LocalDate): String = d.format(LARGA).replaceFirstChar { it.uppercase() }

@Composable
fun Tarjeta(titulo: String? = null, modifier: Modifier = Modifier, contenido: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().vidrio().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (titulo != null) Text(titulo, style = MaterialTheme.typography.titleMedium)
        contenido()
    }
}

@Composable
fun Fila(etiqueta: String, valor: String, destacado: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(
            etiqueta, Modifier.weight(1f).padding(end = 8.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            valor,
            maxLines = 1,
            softWrap = false,
            style = if (destacado) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontFamily = Bricolage,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun CampoMonto(valor: String, alCambiar: (String) -> Unit, etiqueta: String = "Monto (RD$)", modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = valor,
        onValueChange = { nuevo -> alCambiar(nuevo.filter { it.isDigit() || it == '.' || it == ',' }) },
        label = { Text(etiqueta) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier.fillMaxWidth(),
    )
}
