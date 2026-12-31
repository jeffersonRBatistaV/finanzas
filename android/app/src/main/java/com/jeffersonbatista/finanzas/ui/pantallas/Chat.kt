package com.jeffersonbatista.finanzas.ui.pantallas

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.jeffersonbatista.finanzas.ui.tema.Pista
import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffersonbatista.finanzas.chat.EstadoPropuesta
import com.jeffersonbatista.finanzas.chat.MensajeChat
import com.jeffersonbatista.finanzas.ui.AppViewModel
import com.jeffersonbatista.finanzas.ui.tema.ColoresNivel
import com.jeffersonbatista.finanzas.ui.tema.Tinta
import com.jeffersonbatista.finanzas.ui.tema.vidrio

private val SUGERENCIAS = listOf(
    Icons.Filled.Today to "¿Cuánto puedo gastar hoy?",
    Icons.Filled.PieChart to "¿En qué he gastado más esta quincena?",
    Icons.Filled.Flag to "¿Cómo voy con mis metas?",
    Icons.Filled.LocalGasStation to "Anota 500 de gasolina",
)

@Composable
fun PantallaChat(vm: AppViewModel, padding: PaddingValues, alConectar: () -> Unit) {
    val mensajes by vm.chat.collectAsStateWithLifecycle()
    val pensando by vm.pensando.collectAsStateWithLifecycle()
    val restantes by vm.restantes.collectAsStateWithLifecycle()
    var texto by rememberSaveable { mutableStateOf("") }
    val conectado = vm.prefs.configurado
    val visibles = mensajes.withIndex().filter { it.value.visible }
    val lista = rememberLazyListState()
    LaunchedEffect(visibles.size, pensando) { if (visibles.isNotEmpty()) lista.animateScrollToItem(visibles.size + if (pensando) 1 else 0) }

    val dictado = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { dicho ->
                texto = if (texto.isBlank()) dicho else "$texto $dicho"
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
        if (mensajes.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    restantes?.let { if (it == 1) "Te queda 1 mensaje hoy" else "Te quedan $it mensajes hoy" }.orEmpty(),
                    Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = { vm.nuevaConversacion() }, enabled = !pensando) { Text("Nueva conversación") }
            }
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = lista,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (visibles.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Pregúntame por tu dinero", Modifier.padding(horizontal = 6.dp), style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "Conozco tus movimientos, topes, metas y pagos. También anoto y cambio cosas por ti, y siempre te pido confirmar antes.",
                            Modifier.padding(horizontal = 6.dp),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!conectado) {
                            Button(onClick = alConectar, Modifier.fillMaxWidth().padding(top = 6.dp)) { Text("Conectar con mi servidor") }
                            Text(
                                "El chat funciona a través de tu servidor. Cuando lo conectes podrás preguntar cosas como estas:",
                                Modifier.padding(horizontal = 6.dp),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Column(Modifier.fillMaxWidth().padding(top = 6.dp).vidrio().padding(vertical = 4.dp)) {
                            SUGERENCIAS.forEach { (icono, s) ->
                                Row(
                                    Modifier.fillMaxWidth().clickable(enabled = conectado) { vm.enviarChat(s) }.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Medalla(icono, MaterialTheme.colorScheme.primary, 36.dp)
                                    Text(s, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                    }
                }
            }
            items(visibles, key = { it.index }) { (i, m) ->
                when {
                    m.rol == "user" -> Burbuja(m.texto, propia = true)
                    m.error -> Column {
                        Text(m.texto, color = ColoresNivel.excedido, style = MaterialTheme.typography.bodyMedium)
                        if (i == mensajes.lastIndex && !pensando) TextButton(onClick = vm::reintentarChat) { Text("Reintentar") }
                    }
                    else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (m.texto.isNotBlank()) Burbuja(m.texto, propia = false)
                        m.propuesta?.let { TarjetaPropuesta(m) { marcadas, hacer -> vm.confirmarPropuesta(i, marcadas, hacer) } }
                    }
                }
            }
            if (pensando) {
                item {
                    Row(
                        Modifier.vidrio(18.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("Mirando tus cuentas…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                texto, { texto = it }, Modifier.weight(1f).testTag("chat-texto"),
                placeholder = { Text("Escribe o dicta", maxLines = 1) }, maxLines = 4, shape = RoundedCornerShape(26.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = Color.White.copy(alpha = 0.5f),
                    focusedContainerColor = Color.White.copy(alpha = 0.75f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.9f),
                ),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                trailingIcon = {
                    IconButton(onClick = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-DO")
                            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Dime qué necesitas")
                        runCatching { dictado.launch(intent) }
                    }) { Icon(Icons.Filled.Mic, "Dictar") }
                },
            )
            FilledIconButton(
                onClick = { vm.enviarChat(texto); texto = "" }, enabled = conectado && texto.isNotBlank() && !pensando, modifier = Modifier.size(52.dp),
                colors = IconButtonDefaults.filledIconButtonColors(disabledContainerColor = Pista),
            ) { Icon(Icons.AutoMirrored.Filled.Send, "Enviar") }
        }
    }
}

@Composable
private fun Burbuja(texto: String, propia: Boolean) {
    Box(Modifier.fillMaxWidth(), contentAlignment = if (propia) Alignment.CenterEnd else Alignment.CenterStart) {
        val forma = RoundedCornerShape(18.dp)
        if (propia) {
            Text(
                texto,
                Modifier.widthIn(max = 320.dp).background(Tinta, forma).padding(horizontal = 14.dp, vertical = 10.dp),
                color = Color(0xFFF4F6F2),
                style = MaterialTheme.typography.bodyLarge,
            )
        } else {
            // La IA responde en Markdown: se dibuja con su formato
            TextoMarkdown(
                texto, MaterialTheme.colorScheme.onSurface,
                Modifier.fillMaxWidth().vidrio(18.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}

/** Los cambios que propone el chat: se marcan o desmarcan y nada se hace sin "Hacer". */
@Composable
private fun TarjetaPropuesta(m: MensajeChat, responder: (List<Boolean>, Boolean) -> Unit) {
    val p = m.propuesta ?: return
    val pendiente = p.estado == EstadoPropuesta.PENDIENTE
    val marcadas = remember(m.fecha) { mutableStateListOf<Boolean>().apply { addAll(p.acciones.map { it.marcada }) } }
    Column(Modifier.fillMaxWidth().vidrio().padding(14.dp).testTag("propuesta"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            when (p.estado) {
                EstadoPropuesta.PENDIENTE -> if (p.acciones.size == 1) "¿Lo hago?" else "¿Hago estos cambios?"
                EstadoPropuesta.HECHA -> "Hecho"
                EstadoPropuesta.CANCELADA -> "Cancelado"
            },
            style = MaterialTheme.typography.titleSmall,
        )
        p.acciones.forEachIndexed { i, a ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (pendiente && p.acciones.size > 1) {
                    Checkbox(marcadas[i], { marcadas[i] = it })
                } else if (!pendiente) {
                    val (marca, color) = when {
                        p.estado == EstadoPropuesta.CANCELADA || !a.marcada -> "—" to MaterialTheme.colorScheme.onSurfaceVariant
                        a.error != null -> "✗" to ColoresNivel.excedido
                        else -> "✓" to ColoresNivel.ok
                    }
                    Text(marca, Modifier.padding(end = 8.dp), color = color)
                }
                Column(Modifier.weight(1f)) {
                    Text(a.descripcion, style = MaterialTheme.typography.bodyMedium)
                    a.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = ColoresNivel.excedido) }
                }
            }
        }
        if (pendiente) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val cuantas = marcadas.count { it }
                Button(onClick = { responder(marcadas.toList(), true) }, enabled = cuantas > 0) {
                    Text(if (p.acciones.size == 1) "Hacer" else if (cuantas == p.acciones.size) "Hacer todo" else "Hacer $cuantas")
                }
                OutlinedButton(onClick = { responder(marcadas.toList(), false) }) { Text("Cancelar") }
            }
        }
    }
}
