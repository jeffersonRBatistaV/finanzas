package com.jeffersonbatista.finanzas.ui.pantallas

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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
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
import com.jeffersonbatista.finanzas.ui.tema.vidrioSol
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
    "consumo_credito" to "Consumo con tarjeta de crédito (no suma)",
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

    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = vm::quincenaAnterior) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Quincena anterior") }
            Text(
                rango(q),
                modifier = Modifier.weight(1f).clickable { vm.quincenaActual() },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            IconButton(onClick = vm::quincenaSiguiente) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Quincena siguiente") }
        }
        OutlinedTextField(
            texto, vm::buscar,
            placeholder = { Text("Comercio o nota", maxLines = 1) },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = { if (buscando) IconButton(onClick = { vm.buscar("") }) { Icon(Icons.Filled.Close, "Borrar búsqueda") } },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = Color.White.copy(alpha = 0.5f),
                focusedContainerColor = Color.White.copy(alpha = 0.7f),
                unfocusedBorderColor = Color.White.copy(alpha = 0.9f),
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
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
        if (txs.isNotEmpty()) {
            Text(
                "${plural(txs.size, "movimiento", "movimientos")}, ${pesos(Analisis.netoDe(txs, tasa), compacto = true)} en gastos" + if (buscando) " de todo el historial" else "",
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (txs.isEmpty()) {
            Text(if (buscando || filtro != null) "Nada coincide con el filtro." else "No hay movimientos en esta quincena.", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = padding.calculateBottomPadding() + 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            dias.forEach { dia ->
                item(key = "dia-${dia.fecha}") {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp, start = 4.dp, end = 4.dp)) {
                        Text(
                            when (dia.fecha) { hoy -> "Hoy"; hoy.minusDays(1) -> "Ayer"; else -> fechaLarga(dia.fecha) },
                            Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                        )
                        if (dia.total != 0L) {
                            Text(
                                pesos(dia.total, compacto = true), style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                items(dia.movimientos, key = { it.id }) { t -> FilaMovimiento(t, nombres[t.categoriaId]) { abierta = t } }
            }
        }
    }
    abierta?.let { t -> DialogoMovimiento(t, cats, vm) { abierta = null } }
}

@Composable
private fun FilaMovimiento(t: Transaccion, categoria: String?, alTocar: () -> Unit) {
    val sinCategoria = Calculos.porClasificar(t)
    val entra = t.tipo == "reembolso" || t.tipo == "ingreso"
    val detalle = listOfNotNull(
        when {
            sinCategoria -> "sin categoría"
            t.tipo == "gasto" -> categoria ?: "Otros"
            else -> NOMBRE_TIPO[t.tipo] ?: t.tipo
        },
        NOMBRE_FUENTE[t.fuente],
        "sin sincronizar".takeIf { t.pendiente },
    ).joinToString(", ")
    Row(
        Modifier.fillMaxWidth().then(if (sinCategoria) Modifier.vidrioSol() else Modifier.vidrio(16.dp))
            .clickable(onClick = alTocar).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                t.comercio.ifBlank { NOMBRE_TIPO[t.tipo] ?: t.tipo },
                style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                detalle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        val signo = if (entra) "+" else if (t.tipo == "consumo_credito") "" else "-"
        Text(
            signo + pesos(t.montoCentavos, t.moneda),
            fontFamily = Bricolage, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge, maxLines = 1,
            color = when {
                entra -> ColoresNivel.ok
                t.tipo == "consumo_credito" -> MaterialTheme.colorScheme.onSurfaceVariant
                else -> MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

@Composable
private fun DialogoMovimiento(t: Transaccion, cats: List<Categoria>, vm: AppViewModel, cerrar: () -> Unit) {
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
    DialogoApp(
        onDismissRequest = cerrar,
        title = { Text(t.comercio.ifBlank { NOMBRE_TIPO[t.tipo] ?: "" }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Fila("Monto", pesos(t.montoCentavos, t.moneda), destacado = true)
                Fila("Fecha", fechaCorta(LocalDate.parse(t.fecha)))
                Fila("Origen", NOMBRE_FUENTE[t.fuente] ?: t.fuente)
                if (t.alias.isNotBlank()) Fila("También aparece como", t.alias)
                if (t.tipo == "gasto" || t.tipo == "reembolso") {
                    Text("Categoría", style = MaterialTheme.typography.labelLarge)
                    SelectorCategoria(cats, t.categoriaId) { vm.cambiarCategoria(t.copy(nota = nota), it); cerrar() }
                }
                if (t.tipo == "gasto") {
                    val nombres = cats.associate { it.id to it.nombre }
                    val reparto = com.jeffersonbatista.finanzas.dominio.Calculos.repartir(t)
                    if (reparto.size > 1) {
                        Text("Dividido en", style = MaterialTheme.typography.labelLarge)
                        reparto.forEach { (c, m) -> Fila(nombres[c] ?: c, pesos(m, t.moneda)) }
                    }
                    TextButton(onClick = { dividir = true }) {
                        Text(if (reparto.size > 1) "Cambiar división" else "Dividir en varias categorías")
                    }
                }
                if (t.fuente == "manual") {
                    TextButton(onClick = { corrigiendo = true }) { Text("Corregir monto, fecha o comercio") }
                }
                OutlinedTextField(nota, { nota = it }, label = { Text("Nota") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = { if (nota != t.nota) vm.editarNota(t, nota); cerrar() }) { Text("Listo") }
        },
        dismissButton = {
            TextButton(onClick = { confirmarBorrado = true }) { Text("Borrar", color = MaterialTheme.colorScheme.error) }
        },
    )
    if (confirmarBorrado) {
        AlertDialog(
            onDismissRequest = { confirmarBorrado = false },
            title = { Text("¿Borrar este movimiento?") },
            text = { Text("Dejará de contar en los topes. Si vino del banco, no se volverá a leer.") },
            confirmButton = { TextButton(onClick = { vm.borrar(t); confirmarBorrado = false; cerrar() }) { Text("Borrar") } },
            dismissButton = { TextButton(onClick = { confirmarBorrado = false }) { Text("Cancelar") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelectorCategoria(cats: List<Categoria>, actual: String?, alElegir: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        cats.forEach { c ->
            if (c.id == actual) {
                FilterChip(selected = true, onClick = { alElegir(c.id) }, label = { Text(c.nombre) })
            } else {
                SuggestionChip(onClick = { alElegir(c.id) }, label = { Text(c.nombre) })
            }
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
                            androidx.compose.material3.OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth()) {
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
            TextButton(enabled = valido || filas.isEmpty(), onClick = {
                guardar(filas.mapIndexed { i, (c, _) -> com.jeffersonbatista.finanzas.data.local.Parte(c, montos[i]!!) })
            }) { Text(if (filas.isEmpty()) "Quitar división" else "Guardar") }
        },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
    )
}
