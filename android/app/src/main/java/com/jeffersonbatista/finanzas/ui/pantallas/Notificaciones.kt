package com.jeffersonbatista.finanzas.ui.pantallas

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffersonbatista.finanzas.notif.Bandeja
import com.jeffersonbatista.finanzas.ui.AppViewModel
import com.jeffersonbatista.finanzas.ui.tema.ColoresNivel
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Campanita de la barra de arriba, con el número de lo que no has visto. */
@Composable
fun BotonNotificaciones(vm: AppViewModel, abrir: () -> Unit) {
    val n by vm.noLeidas.collectAsStateWithLifecycle()
    IconButton(onClick = abrir) {
        BadgedBox(badge = { if (n > 0) Badge { Text(if (n > 9) "9+" else "$n") } }) {
            Icon(
                if (n > 0) Icons.Filled.Notifications else Icons.Outlined.Notifications,
                if (n > 0) "Notificaciones, $n sin ver" else "Notificaciones",
            )
        }
    }
}

/** Lo que pasa ahora (alertas vigentes) y lo que la app te notificó en los últimos 30 días. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HojaNotificaciones(vm: AppViewModel, cerrar: () -> Unit, ir: (String) -> Unit) {
    val alertas by vm.alertasVigentes.collectAsStateWithLifecycle()
    val avisos by vm.avisos.collectAsStateWithLifecycle()
    // Al abrirla, todo queda leído; lo que llegue con la hoja abierta también
    LaunchedEffect(avisos, alertas) { vm.bandejaVista() }
    val hoy = remember { LocalDate.now() }
    val zona = remember { ZoneId.systemDefault() }
    val historial = avisos.orEmpty()

    ModalBottomSheet(onDismissRequest = cerrar) {
        LazyColumn(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { Text("Notificaciones", style = MaterialTheme.typography.titleLarge) }
            if (alertas.isEmpty() && historial.isEmpty()) {
                item {
                    Text(
                        "Nada por ahora. Aquí verás los avisos de topes, el límite del día, recordatorios de pagos y resúmenes.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 24.dp),
                    )
                }
            }
            if (alertas.isNotEmpty()) {
                item { Seccion("Ahora") }
                items(alertas, key = { "a-" + it.clave }) { a ->
                    Fila(a.titulo, a.texto, null, a.gravedad == 0) { cerrar(); ir(a.destino) }
                }
            }
            if (historial.isNotEmpty()) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Seccion("Últimos 30 días", Modifier.weight(1f))
                        TextButton(onClick = { vm.borrarHistorial() }) { Text("Borrar") }
                    }
                }
                items(historial, key = { "h-${it.ms}-${it.titulo.hashCode()}" }) { av ->
                    val momento = LocalDateTime.ofInstant(Instant.ofEpochMilli(av.ms), zona)
                    Fila(av.titulo, av.texto, Bandeja.cuando(momento, hoy), false) { cerrar(); ir(av.destino) }
                }
            }
            item { Text("", Modifier.padding(bottom = 8.dp)) }
        }
    }
}

@Composable
private fun Seccion(texto: String, modifier: Modifier = Modifier) {
    Text(texto, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = modifier)
}

@Composable
private fun Fila(titulo: String, texto: String, cuando: String?, grave: Boolean, tocar: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = tocar).padding(vertical = 2.dp)) {
        Text(
            titulo,
            style = MaterialTheme.typography.titleSmall,
            color = if (grave) ColoresNivel.excedido else MaterialTheme.colorScheme.onSurface,
        )
        if (texto.isNotBlank()) {
            Text(
                texto, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
        }
        if (cuando != null) {
            Text(cuando, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
