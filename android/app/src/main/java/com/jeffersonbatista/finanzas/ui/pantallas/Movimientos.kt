package com.jeffersonbatista.finanzas.ui.pantallas

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.platform.LocalView
import com.jeffersonbatista.finanzas.dominio.nombreComercio
import com.jeffersonbatista.finanzas.dominio.pesosEnteros
import com.jeffersonbatista.finanzas.ui.tema.Tinta
import com.jeffersonbatista.finanzas.ui.tema.colorDeCategoria
import com.jeffersonbatista.finanzas.ui.tema.iconoCategoria
import com.jeffersonbatista.finanzas.ui.tema.iconoTipo
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.verticalScroll
import com.jeffersonbatista.finanzas.dominio.aCentavos
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffersonbatista.finanzas.data.local.Categoria
import com.jeffersonbatista.finanzas.data.local.Transaccion
import com.jeffersonbatista.finanzas.dominio.CATEGORIA_POR_DEFECTO
import com.jeffersonbatista.finanzas.dominio.Analisis
import com.jeffersonbatista.finanzas.dominio.Calculos
import com.jeffersonbatista.finanzas.dominio.pesos
import com.jeffersonbatista.finanzas.dominio.plural
import com.jeffersonbatista.finanzas.ui.POR_CLASIFICAR
import com.jeffersonbatista.finanzas.ui.AppViewModel
import com.jeffersonbatista.finanzas.ui.tema.ColoresNivel
import com.jeffersonbatista.finanzas.ui.tema.Bricolage
import com.jeffersonbatista.finanzas.ui.tema.vidrio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import java.time.LocalDate

private val NOMBRE_TIPO = mapOf(
    "gasto" to "Gasto",
    "reembolso" to "Reembolso",
    "ingreso" to "Ingreso",
    "pago_tarjeta" to "Pago a la tarjeta",
    "consumo_credito" to "Consumo con tarjeta de crédito",
)
private val NOMBRE_FUENTE = mapOf(
    "popular" to "Banco Popular",
    "paypal_correo" to "Recibo de PayPal",
    "paypal_notif" to "Notificación de PayPal",
    "manual" to "Anotado a mano",
)

@Composable
fun PantallaMovimientos(vm: AppViewModel, padding: PaddingValues) {
    val q by vm.quincena.collectAsStateWithLifecycle()
    val txs by vm.movimientos.collectAsStateWithLifecycle()
    val cats by vm.categorias.collectAsStateWithLifecycle()
    val nombres = cats.associate { it.id to it.nombre }
    var abierta by remember { mutableStateOf<Transaccion?>(null) }
    val texto by vm.busqueda.collectAsStateWithLifecycle()
    val filtro by vm.filtroCategoria.collectAsStateWithLifecycle()
    val buscando = texto.isNotBlank()
    val presupuesto by vm.presupuesto.collectAsStateWithLifecycle()
    val tasa = presupuesto.tasaUsdDop
    val dias = remember(txs, tasa) { Analisis.porDias(txs, tasa) }
    val hoy = LocalDate.now()
    val resumen by vm.resumen.collectAsStateWithLifecycle()

    if (resumen == null) return Esqueleto(padding)

    Refrescable(vm, padding.calculateTopPadding()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 20.dp),
        ) {
            item(key = "quincena") { SelectorQuincena(q, vm, Modifier.padding(horizontal = 16.dp)) }
            item(key = "buscar") {
                OutlinedTextField(
                    texto, vm::buscar,
                    placeholder = { Text("Buscar comercio o nota", maxLines = 1) },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    trailingIcon = { if (buscando) IconButton(onClick = { vm.buscar("") }) { Icon(Icons.Filled.Close, "Borrar búsqueda") } },
                    singleLine = true,
                    shape = RoundedCornerShape(26.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = Color.White.copy(alpha = 0.5f),
                        focusedContainerColor = Color.White.copy(alpha = 0.7f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.9f),
                    ),
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp),
                )
            }
            item(key = "filtros") {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(selected = filtro == null, onClick = { vm.filtrarCategoria(null) }, label = { Text("Todas") })
                    if (filtro == POR_CLASIFICAR || txs.any { Calculos.porClasificar(it) }) {
                        FilterChip(
                            selected = filtro == POR_CLASIFICAR,
                            onClick = { vm.filtrarCategoria(if (filtro == POR_CLASIFICAR) null else POR_CLASIFICAR) },
                            label = { Text("Por clasificar") },
                        )
                    }
                    cats.forEach { c ->
                        FilterChip(selected = filtro == c.id, onClick = { vm.filtrarCategoria(if (filtro == c.id) null else c.id) }, label = { Text(c.nombre) })
                    }
                }
            }
            if (txs.isEmpty()) {
                item(key = "vacio") {
                    if (buscando || filtro != null) {
                        EstadoVacio(Icons.Filled.Search, "Nada coincide", "Prueba con otro nombre u otra categoría.", "Quitar filtros") {
                            vm.buscar("")
                            vm.filtrarCategoria(null)
                        }
                    } else {
                        EstadoVacio(
                            Icons.AutoMirrored.Filled.ReceiptLong, "Sin movimientos en esta quincena",
                            "Los gastos del banco llegan solos. Lo que pagues en efectivo se anota con el botón de más.",
                        )
                    }
                }
            } else {
                item(key = "total") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp)) {
                        Text(
                            plural(txs.size, "movimiento", "movimientos") + if (buscando) " en todo el historial" else "",
                            Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text("${pesosEnteros(Analisis.netoDe(txs, tasa))} gastados", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            items(dias, key = { "dia-${it.fecha}" }) { dia ->
                Column(Modifier.animateItem().padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
                    Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, bottom = 8.dp)) {
                        Text(
                            when (dia.fecha) { hoy -> "Hoy"; hoy.minusDays(1) -> "Ayer"; else -> fechaLarga(dia.fecha) },
                            Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                        )
                        if (dia.total != 0L) {
                            Text(pesosEnteros(dia.total), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Column(Modifier.fillMaxWidth().vidrio().padding(vertical = 4.dp)) {
                        dia.movimientos.forEach { t -> FilaMovimiento(t, nombres[t.categoriaId]) { abierta = t } }
                    }
                }
            }
        }
    }
    abierta?.let { t -> HojaMovimiento(t, cats, vm) { abierta = null } }
}

@Composable
private fun FilaMovimiento(t: Transaccion, categoria: String?, alTocar: () -> Unit) {
    val sinCategoria = Calculos.porClasificar(t)
    val entra = t.tipo == "reembolso" || t.tipo == "ingreso"
    Row(
        Modifier.fillMaxWidth().clickable(onClick = alTocar).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Medalla(
            if (sinCategoria) Icons.Filled.QuestionMark else iconoTipo(t.tipo, t.categoriaId),
            when {
                sinCategoria -> ColoresNivel.aviso
                entra -> ColoresNivel.ok
                Calculos.esGasto(t) -> colorDeCategoria(t.categoriaId)
                else -> Tinta
            },
        )
        Column(Modifier.weight(1f)) {
            Text(
                nombreComercio(t.comercio.ifBlank { NOMBRE_TIPO[t.tipo] ?: t.tipo }),
                style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    when {
                        sinCategoria -> "Elige su categoría"
                        Calculos.esGasto(t) -> categoria ?: "Otros"
                        else -> NOMBRE_TIPO[t.tipo] ?: t.tipo
                    },
                    Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodySmall,
                    color = if (sinCategoria) ColoresNivel.aviso else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (t.pendiente) Icon(Icons.Outlined.CloudUpload, "Falta sincronizar", Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            signoDe(t) + pesos(t.montoCentavos, t.moneda, compacto = true),
            fontFamily = Bricolage, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge, maxLines = 1,
            color = when {
                entra -> ColoresNivel.ok
                t.tipo == "consumo_credito" && !Calculos.esGasto(t) -> MaterialTheme.colorScheme.onSurfaceVariant
                else -> MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

private fun signoDe(t: Transaccion) = when (t.tipo) { "reembolso", "ingreso" -> "+"; "consumo_credito" -> if (Calculos.esGasto(t)) "-" else ""; else -> "-" }

@Composable
private fun HojaMovimiento(t: Transaccion, cats: List<Categoria>, vm: AppViewModel, cerrar: () -> Unit) {
    var nota by remember { mutableStateOf(t.nota) }
    var confirmarBorrado by remember { mutableStateOf(false) }
    var corrigiendo by remember { mutableStateOf(false) }
    var dividir by remember { mutableStateOf(false) }
    if (dividir) {
        DialogoDividir(t, cats, cerrar = { dividir = false }) { partes -> vm.dividir(t.copy(nota = nota), partes); cerrar() }
        return
    }
    if (corrigiendo) {
        DialogoRegistro(cats, cerrar = { corrigiendo = false }, inicial = t.copy(nota = nota)) { tipo, monto, fecha, comercio, cat, nueva ->
            vm.corregir(t, tipo, monto, fecha, comercio, cat, nueva)
            cerrar()
        }
        return
    }
    val vista = LocalView.current
    HojaApp(
        titulo = nombreComercio(t.comercio.ifBlank { NOMBRE_TIPO[t.tipo] ?: "" }),
        cerrar = cerrar,
        cambios = nota != t.nota,
        pie = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { confirmarBorrado = true }) { Text("Borrar", color = MaterialTheme.colorScheme.error) }
                Button(onClick = { if (nota != t.nota) vm.editarNota(t, nota); cerrar() }, modifier = Modifier.weight(1f).height(48.dp)) { Text("Listo") }
            }
        },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                signoDe(t) + pesos(t.montoCentavos, t.moneda, compacto = true), style = MaterialTheme.typography.headlineMedium,
                color = if (signoDe(t) == "+") ColoresNivel.ok else MaterialTheme.colorScheme.onSurface,
            )
            Fila("Fecha", fechaLarga(LocalDate.parse(t.fecha)))
            Fila("Origen", NOMBRE_FUENTE[t.fuente] ?: t.fuente)
            if (t.alias.isNotBlank()) Fila("También aparece como", t.alias)
            if (t.pendiente) Fila("Estado", "Falta sincronizar")
            if (Calculos.esGasto(t) || t.tipo == "reembolso") {
                Text("Categoría", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleSmall)
                SelectorCategoria(cats, t.categoriaId) { vista.vibrarHecho(); vm.cambiarCategoria(t.copy(nota = nota), it); cerrar() }
            }
            if (Calculos.esGasto(t)) {
                val nombres = cats.associate { it.id to it.nombre }
                val reparto = Calculos.repartir(t)
                if (reparto.size > 1) {
                    Text("Dividido en", style = MaterialTheme.typography.titleSmall)
                    reparto.forEach { (c, m) -> Fila(nombres[c] ?: c, pesos(m, t.moneda)) }
                }
                OutlinedButton(onClick = { dividir = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (reparto.size > 1) "Cambiar división" else "Dividir en varias categorías")
                }
            }
            if (t.fuente == "manual") {
                OutlinedButton(onClick = { corrigiendo = true }, modifier = Modifier.fillMaxWidth()) { Text("Corregir monto, fecha o comercio") }
            }
            OutlinedTextField(nota, { nota = it }, label = { Text("Nota") }, modifier = Modifier.fillMaxWidth())
        }
    }
    if (confirmarBorrado) {
        DialogoApp(
            onDismissRequest = { confirmarBorrado = false },
            title = { Text("¿Borrar este movimiento?") },
            text = { Text("Dejará de contar en los topes. Si vino del banco, no se volverá a leer.") },
            confirmButton = { Button(onClick = { vm.borrar(t); confirmarBorrado = false; cerrar() }, colors = BotonBorrar()) { Text("Borrar") } },
            dismissButton = { TextButton(onClick = { confirmarBorrado = false }) { Text("Cancelar") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelectorCategoria(cats: List<Categoria>, actual: String?, alElegir: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        cats.forEach { c ->
            FilterChip(
                selected = c.id == actual, onClick = { alElegir(c.id) }, label = { Text(c.nombre) },
                leadingIcon = { Icon(iconoCategoria(c.id), null, Modifier.size(FilterChipDefaults.IconSize)) },
            )
        }
    }
}

/** Reparte un gasto (por ejemplo, una compra en el súper con comida y artículos de casa). */
@Composable
private fun DialogoDividir(
    t: Transaccion,
    cats: List<Categoria>,
    cerrar: () -> Unit,
    guardar: (List<com.jeffersonbatista.finanzas.data.local.Parte>) -> Unit,
) {
    val nombres = cats.associate { it.id to it.nombre }
    val principal = t.categoriaId ?: CATEGORIA_POR_DEFECTO
    val filas = remember {
        androidx.compose.runtime.mutableStateListOf<Pair<String, String>>().apply {
            com.jeffersonbatista.finanzas.dominio.Calculos.leerPartes(t)
                .forEach { add(it.categoriaId to (it.montoCentavos / 100.0).toString().removeSuffix(".0")) }
            if (isEmpty()) add((cats.firstOrNull { it.id != principal }?.id ?: principal) to "")
        }
    }
    val montos = filas.map { aCentavos(it.second) }
    val asignado = montos.sumOf { it ?: 0 }
    val resto = t.montoCentavos - asignado
    val valido = montos.all { it != null && it > 0 } && resto >= 0 && filas.none { it.first == principal }
    DialogoApp(
        onDismissRequest = cerrar,
        title = { Text("Dividir ${pesos(t.montoCentavos, t.moneda)}") },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                filas.forEachIndexed { i, (cat, monto) ->
                    var abierto by remember { mutableStateOf(false) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(nombres[cat] ?: cat, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            androidx.compose.material3.DropdownMenu(abierto, { abierto = false }) {
                                cats.filter { it.id != principal }.forEach { c ->
                                    androidx.compose.material3.DropdownMenuItem(
                                        text = { Text(c.nombre) },
                                        onClick = { filas[i] = c.id to monto; abierto = false },
                                    )
                                }
                            }
                        }
                        CampoMonto(monto, { filas[i] = cat to it }, etiqueta = "RD$", modifier = Modifier.weight(1f).padding(start = 8.dp))
                        IconButton(onClick = { filas.removeAt(i) }) { Icon(Icons.Filled.Close, "Quitar parte") }
                    }
                }
                if (filas.size < 4) {
                    TextButton(onClick = { filas.add((cats.firstOrNull { it.id != principal }?.id ?: principal) to "") }) {
                        Text("Añadir parte")
                    }
                }
                Fila(
                    "Queda en ${nombres[principal] ?: principal}",
                    if (resto >= 0) pesos(resto, t.moneda) else "Te pasas por ${pesos(-resto, t.moneda)}",
                    destacado = true,
                )
            }
        },
        confirmButton = {
            Button(enabled = valido || filas.isEmpty(), onClick = {
                guardar(filas.mapIndexed { i, (c, _) -> com.jeffersonbatista.finanzas.data.local.Parte(c, montos[i]!!) })
            }) { Text(if (filas.isEmpty()) "Quitar división" else "Guardar") }
        },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
    )
}
