package com.jeffersonbatista.finanzas.ui.pantallas

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffersonbatista.finanzas.data.local.Categoria
import com.jeffersonbatista.finanzas.dominio.CATEGORIA_POR_DEFECTO
import com.jeffersonbatista.finanzas.dominio.PagoFijo
import com.jeffersonbatista.finanzas.dominio.PagosFijos
import com.jeffersonbatista.finanzas.dominio.aCentavos
import com.jeffersonbatista.finanzas.dominio.centavosEnPesos
import com.jeffersonbatista.finanzas.dominio.normalizar
import com.jeffersonbatista.finanzas.dominio.pesos
import com.jeffersonbatista.finanzas.ui.AppViewModel

@Composable
fun TarjetaCategorias(vm: AppViewModel) {
    val cats by vm.categorias.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    var editando by remember { mutableStateOf<Categoria?>(null) }
    var creando by remember { mutableStateOf(false) }
    Tarjeta("Categorías y topes") {
        Text("Toca una para cambiar su nombre o su tope por quincena.", style = MaterialTheme.typography.bodySmall)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Arrastrar sobrantes")
                Text(
                    "Lo que no gastes de un tope se suma al de la quincena siguiente.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = config["arrastre_sobrantes"] == "1",
                onCheckedChange = { vm.guardarConfig("arrastre_sobrantes", if (it) "1" else "0") },
            )
        }
        cats.forEach { c ->
            Row(Modifier.fillMaxWidth().clickable { editando = c }.padding(vertical = 8.dp)) {
                Text(c.nombre, Modifier.weight(1f))
                Text(c.topeCentavos?.let { pesos(it, compacto = true) } ?: "Sin tope", color = MaterialTheme.colorScheme.primary)
            }
        }
        OutlinedButton(onClick = { creando = true }, modifier = Modifier.fillMaxWidth()) { Text("Nueva categoría") }
    }
    if (creando || editando != null) {
        DialogoCategoria(editando, cats, vm) { creando = false; editando = null }
    }
}

@Composable
private fun DialogoCategoria(c: Categoria?, cats: List<Categoria>, vm: AppViewModel, cerrar: () -> Unit) {
    var nombre by remember { mutableStateOf(c?.nombre ?: "") }
    var tope by remember { mutableStateOf(centavosEnPesos(c?.topeCentavos)) }
    var palabras by remember { mutableStateOf("") }
    var borrando by remember { mutableStateOf(false) }
    val repetido = cats.any { it.id != c?.id && normalizar(it.nombre) == normalizar(nombre) }
    val centavos = aCentavos(tope)
    if (borrando && c != null) {
        AlertDialog(
            onDismissRequest = { borrando = false },
            title = { Text("¿Borrar ${c.nombre}?") },
            text = { Text("Sus movimientos pasarán a Otros.") },
            confirmButton = { TextButton(onClick = { vm.borrarCategoria(c); cerrar() }) { Text("Borrar", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { borrando = false }) { Text("Cancelar") } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = cerrar,
        title = { Text(if (c == null) "Nueva categoría" else "Editar categoría") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    nombre, { nombre = it }, label = { Text("Nombre") }, singleLine = true, isError = repetido,
                    supportingText = if (repetido) ({ Text("Ya existe una con ese nombre") }) else null, modifier = Modifier.fillMaxWidth(),
                )
                CampoMonto(tope, { tope = it }, etiqueta = "Tope por quincena (opcional)")
                if (c == null) {
                    OutlinedTextField(
                        palabras, { palabras = it }, label = { Text("Comercios (opcional)") }, modifier = Modifier.fillMaxWidth(),
                        supportingText = { Text("Separados por comas. Sus gastos irán solos a esta categoría.") },
                    )
                } else if (c.id != CATEGORIA_POR_DEFECTO) {
                    TextButton(onClick = { borrando = true }) { Text("Borrar categoría", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = nombre.isNotBlank() && !repetido && (tope.isBlank() || centavos != null),
                onClick = {
                    if (c == null) vm.crearCategoria(nombre, centavos, palabras.split(','))
                    else vm.guardarCategoria(c.copy(nombre = nombre.trim(), topeCentavos = centavos))
                    cerrar()
                },
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
    )
}

@Composable
fun TarjetaPagosFijos(vm: AppViewModel) {
    val config by vm.config.collectAsStateWithLifecycle()
    val pagos = PagosFijos.desde(config)
    var editando by remember { mutableStateOf<PagoFijo?>(null) }
    var creando by remember { mutableStateOf(false) }
    Tarjeta("Pagos fijos") {
        Text(
            "Se apartan solos de cada quincena y la app te pregunta si ya los pagaste. Las suscripciones que detecta no hace falta añadirlas.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        pagos.forEach { p ->
            Row(Modifier.fillMaxWidth().clickable { editando = p }.padding(vertical = 8.dp)) {
                Text("${p.nombre}, día ${p.dia}", Modifier.weight(1f))
                Text(pesos(p.montoCentavos, compacto = true), color = MaterialTheme.colorScheme.primary)
            }
        }
        OutlinedButton(onClick = { creando = true }, modifier = Modifier.fillMaxWidth()) { Text("Nuevo pago fijo") }
    }
    if (creando || editando != null) {
        DialogoPagoFijo(editando, { creando = false; editando = null }) { vm.guardarPagoFijo(it) }
    }
}

@Composable
private fun DialogoPagoFijo(p: PagoFijo?, cerrar: () -> Unit, guardar: (PagoFijo) -> Unit) {
    var nombre by remember { mutableStateOf(p?.nombre ?: "") }
    var monto by remember { mutableStateOf(centavosEnPesos(p?.montoCentavos)) }
    var dia by remember { mutableStateOf(p?.dia?.toString() ?: "") }
    var comercio by remember { mutableStateOf(p?.comercio ?: "") }
    val centavos = aCentavos(monto)
    val d = dia.toIntOrNull()?.takeIf { it in 1..31 }
    AlertDialog(
        onDismissRequest = cerrar,
        title = { Text(if (p == null) "Nuevo pago fijo" else "Editar pago fijo") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(nombre, { nombre = it }, label = { Text("Nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                CampoMonto(monto, { monto = it })
                OutlinedTextField(
                    dia, { v -> dia = v.filter { it.isDigit() }.take(2) }, label = { Text("Día del mes") }, singleLine = true,
                    isError = dia.isNotEmpty() && d == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    comercio, { comercio = it }, label = { Text("Nombre en el banco (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("Si el banco avisa el cargo, no hará falta preguntarte.") },
                )
                if (p != null) {
                    TextButton(onClick = { guardar(p.copy(activo = false)); cerrar() }) {
                        Text("Quitar pago fijo", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = nombre.isNotBlank() && centavos != null && centavos > 0L && d != null,
                onClick = {
                    val id = p?.id ?: java.util.UUID.randomUUID().toString()
                    guardar(PagoFijo(id, nombre.trim(), centavos!!, d!!, comercio.trim()))
                    cerrar()
                },
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
    )
}
