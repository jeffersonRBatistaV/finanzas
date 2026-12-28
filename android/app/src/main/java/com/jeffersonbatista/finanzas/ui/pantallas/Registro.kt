package com.jeffersonbatista.finanzas.ui.pantallas

import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.material3.SelectableDates
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jeffersonbatista.finanzas.data.local.Categoria
import com.jeffersonbatista.finanzas.data.local.Transaccion
import com.jeffersonbatista.finanzas.dominio.ComercioUsado
import com.jeffersonbatista.finanzas.dominio.EstadoLimite
import com.jeffersonbatista.finanzas.dominio.Limite
import com.jeffersonbatista.finanzas.dominio.Sugerencias
import com.jeffersonbatista.finanzas.dominio.aCentavos
import com.jeffersonbatista.finanzas.dominio.centavosEnPesos
import com.jeffersonbatista.finanzas.ui.tema.Bricolage
import com.jeffersonbatista.finanzas.ui.tema.ColoresNivel
import com.jeffersonbatista.finanzas.ui.tema.Mar
import com.jeffersonbatista.finanzas.ui.tema.iconoCategoria
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private val TIPOS = listOf("gasto" to "Gasto", "ingreso" to "Ingreso", "reembolso" to "Reembolso", "pago_tarjeta" to "Pago tarjeta")

/** Registro rápido: el monto primero y en grande; el comercio se elige de los que ya usas. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DialogoRegistro(
    cats: List<Categoria>,
    cerrar: () -> Unit,
    /** Para avisar cómo queda el día; null si no hay límite. */
    limite: EstadoLimite? = null,
    /** Donde ya gastaste, para sugerirlos. */
    comercios: List<ComercioUsado> = emptyList(),
    /** El movimiento que se corrige; null si es nuevo. */
    inicial: Transaccion? = null,
    guardar: (tipo: String, monto: Long, fecha: LocalDate, comercio: String, categoriaId: String?, nota: String) -> Unit,
) {
    var tipo by rememberSaveable { mutableStateOf(inicial?.tipo ?: "gasto") }
    var monto by rememberSaveable { mutableStateOf(centavosEnPesos(inicial?.montoCentavos)) }
    var comercio by rememberSaveable { mutableStateOf(inicial?.comercio.orEmpty()) }
    var categoria by rememberSaveable { mutableStateOf(inicial?.categoriaId) }
    /** La categoría vino con un comercio sugerido: si el comercio cambia, ya no vale. */
    var categoriaSugerida by rememberSaveable { mutableStateOf(false) }
    var nota by rememberSaveable { mutableStateOf(inicial?.nota.orEmpty()) }
    var fecha by rememberSaveable { mutableStateOf(inicial?.let { LocalDate.parse(it.fecha) } ?: LocalDate.now()) }
    var elegirFecha by remember { mutableStateOf(false) }
    val centavos = aCentavos(monto)
    val valido = centavos != null && centavos > 0 && (tipo == "pago_tarjeta" || comercio.isNotBlank())
    val vista = LocalView.current
    val foco = remember { FocusRequester() }
    val gestorFoco = LocalFocusManager.current
    if (inicial == null) {
        LaunchedEffect(Unit) {
            delay(200)
            runCatching { foco.requestFocus() }
        }
    }

    val tipos = @Composable {
        FilaDeslizable {
            TIPOS.forEach { (clave, nombre) ->
                FilterChip(selected = tipo == clave, onClick = { tipo = clave }, label = { Text(nombre, maxLines = 1) })
            }
        }
    }

    HojaApp(
        titulo = if (inicial == null) "Anotar" else "Corregir",
        cerrar = cerrar,
        cambios = if (inicial == null) monto.isNotBlank() || comercio.isNotBlank() || nota.isNotBlank()
        else monto != centavosEnPesos(inicial.montoCentavos) || comercio != inicial.comercio || nota != inicial.nota ||
            tipo != inicial.tipo || categoria != inicial.categoriaId || fecha.toString() != inicial.fecha,
        // Al anotar, el tipo va en la línea del título: con el teclado abierto cada línea cuenta
        encabezado = tipos.takeIf { inicial == null },
        pie = {
            Button(
                enabled = valido, modifier = Modifier.fillMaxWidth().height(50.dp),
                onClick = {
                    vista.vibrarHecho()
                    guardar(tipo, centavos!!, fecha, if (tipo == "pago_tarjeta") "Pago tarjeta de crédito" else comercio, categoria.takeIf { tipo != "ingreso" }, nota)
                    cerrar()
                },
            ) { Text("Guardar") }
        },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (inicial != null) tipos()
            CampoCifra(monto, { monto = it }, Modifier.focusRequester(foco))
            if (inicial == null && tipo == "gasto" && fecha == LocalDate.now() && centavos != null && centavos > 0 && limite?.activo == true) {
                Text(
                    Limite.efecto(limite, centavos),
                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                    color = if (limite.quedaHoy < centavos) ColoresNivel.excedido else ColoresNivel.ok,
                )
            }
            if (tipo != "pago_tarjeta") {
                // Encima del campo: debajo las taparía el teclado justo al escribir
                if (tipo == "gasto" && inicial == null) {
                    val sugeridos = remember(comercios, comercio) { Sugerencias.para(comercios, comercio) }
                    if (sugeridos.isNotEmpty()) {
                        FilaDeslizable {
                            sugeridos.forEach { s ->
                                SuggestionChip(
                                    onClick = {
                                        comercio = s.nombre
                                        if (categoria == null || categoriaSugerida) { categoria = s.categoriaId; categoriaSugerida = true }
                                        // Lo que sigue: el monto si falta; si no, cerrar el teclado para ver la categoría
                                        if (centavos == null || centavos <= 0) runCatching { foco.requestFocus() } else gestorFoco.clearFocus()
                                    },
                                    label = { Text(s.nombre, maxLines = 1) },
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    comercio, { comercio = it; if (categoriaSugerida) { categoria = null; categoriaSugerida = false } },
                    label = { Text(when (tipo) { "reembolso" -> "De quién (ej. Viamar)"; "ingreso" -> "De dónde (ej. venta, trabajo extra)"; else -> "Comercio" }) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                )
                if (tipo != "ingreso") {
                    Text("Categoría (si no eliges, se adivina)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FilaDeslizable {
                        cats.sortedByDescending { it.id == categoria }.forEach { c ->
                            FilterChip(
                                selected = c.id == categoria, onClick = { categoria = if (categoria == c.id) null else c.id; categoriaSugerida = false }, label = { Text(c.nombre) },
                                leadingIcon = { Icon(iconoCategoria(c.id), null, Modifier.size(FilterChipDefaults.IconSize)) },
                            )
                        }
                    }
                } else {
                    Text(
                        "Suma a tu disponible de esta quincena. Los depósitos y transferencias que avisa el banco llegan solos.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val hoy = LocalDate.now()
            FilaDeslizable {
                FilterChip(selected = fecha == hoy, onClick = { fecha = hoy }, label = { Text("Hoy") })
                FilterChip(selected = fecha == hoy.minusDays(1), onClick = { fecha = hoy.minusDays(1) }, label = { Text("Ayer") })
                val otra = fecha != hoy && fecha != hoy.minusDays(1)
                FilterChip(selected = otra, onClick = { elegirFecha = true }, label = { Text(if (otra) fechaLarga(fecha) else "Otro día") })
            }
            OutlinedTextField(
                nota, { nota = it }, label = { Text("Nota (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            )
        }
    }

    if (elegirFecha) {
        val estado = rememberDatePickerState(
            initialSelectedDateMillis = fecha.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
            // Lo que aún no pasa no se anota: quedaría en una quincena que todavía no se puede abrir
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) =
                    !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isAfter(LocalDate.now())
                override fun isSelectableYear(year: Int) = year <= LocalDate.now().year
            },
        )
        DatePickerDialog(
            onDismissRequest = { elegirFecha = false },
            confirmButton = {
                TextButton(onClick = {
                    estado.selectedDateMillis?.let { fecha = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    elegirFecha = false
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { elegirFecha = false }) { Text("Cancelar") } },
        ) { DatePicker(estado) }
    }
}

@Composable
private fun FilaDeslizable(contenido: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { contenido() }
}

/** El monto en grande, con los miles separados mientras se escribe. */
@Composable
private fun CampoCifra(valor: String, alCambiar: (String) -> Unit, modifier: Modifier) {
    val estilo = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.Bold, fontSize = 40.sp, color = MaterialTheme.colorScheme.onSurface)
    BasicTextField(
        value = valor,
        onValueChange = { n -> n.filter { it.isDigit() || it == '.' }.let { if (it.length <= 12 && it.count { c -> c == '.' } <= 1) alCambiar(it) } },
        modifier = modifier.fillMaxWidth().semantics { contentDescription = "Monto (RD$)" },
        textStyle = estilo, singleLine = true, cursorBrush = SolidColor(Mar),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
        visualTransformation = Miles,
        decorationBox = { campo ->
            Row(Modifier.padding(vertical = 2.dp)) {
                Text("RD$", Modifier.alignByBaseline().padding(end = 8.dp), fontFamily = Bricolage, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, color = Mar)
                androidx.compose.foundation.layout.Box(Modifier.weight(1f).alignByBaseline(), contentAlignment = Alignment.CenterStart) {
                    if (valor.isEmpty()) Text("0", style = estilo, color = Color(0x3316283A))
                    campo()
                }
            }
        },
    )
}

/** 1500000.5 se ve 1,500,000.5; el texto guardado no lleva comas. */
internal object Miles : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val t = text.text
        val n = t.indexOf('.').let { if (it < 0) t.length else it }
        fun lleva(i: Int) = i in 1 until n && (n - i) % 3 == 0
        val visto = buildString { t.forEachIndexed { i, c -> if (lleva(i)) append(','); append(c) } }
        /** Dónde queda en pantalla el cursor que está en [i]. */
        fun aPantalla(i: Int) = i + (1 until i).count { lleva(it) }
        return TransformedText(
            AnnotatedString(visto),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int) = aPantalla(offset)
                override fun transformedToOriginal(offset: Int) = (0..t.length).last { aPantalla(it) <= offset }
            },
        )
    }
}
