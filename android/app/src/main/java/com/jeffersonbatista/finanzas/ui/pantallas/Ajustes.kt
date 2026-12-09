package com.jeffersonbatista.finanzas.ui.pantallas

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffersonbatista.finanzas.data.local.Categoria
import com.jeffersonbatista.finanzas.dominio.Presupuesto
import com.jeffersonbatista.finanzas.dominio.aCentavos
import com.jeffersonbatista.finanzas.dominio.centavosEnPesos
import com.jeffersonbatista.finanzas.dominio.pesos
import com.jeffersonbatista.finanzas.notif.puedeNotificar
import com.jeffersonbatista.finanzas.ui.AppViewModel

@Composable
fun PantallaAjustes(vm: AppViewModel, padding: PaddingValues, pedirPermisoNotificaciones: () -> Unit) {
    val context = LocalContext.current
    val cats by vm.categorias.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    val estado by vm.prefs.estadoSync.collectAsStateWithLifecycle()
    var url by remember { mutableStateOf(vm.prefs.servidor) }
    var token by remember { mutableStateOf("") }
    var editandoCat by remember { mutableStateOf<Categoria?>(null) }
    var editandoClave by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Tarjeta("Servidor") {
            OutlinedTextField(url, { url = it }, label = { Text("Dirección (https://...)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                token, { token = it },
                label = { Text(if (vm.prefs.token.isEmpty()) "Token" else "Token (guardado; escribe uno nuevo para cambiarlo)") },
                singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
            )
            Text(estado, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.guardarServidor(url, token); token = "" }) { Text("Guardar y sincronizar") }
                OutlinedButton(onClick = { vm.sincronizarAhora() }) { Text("Sincronizar") }
            }
        }

        Tarjeta("App") {
            val nueva by vm.nuevaVersion.collectAsStateWithLifecycle()
            val bajando by vm.actualizando.collectAsStateWithLifecycle()
            Text("Versión instalada: ${vm.actualizador.nombreActual}", style = MaterialTheme.typography.bodyMedium)
            val v = nueva
            if (v != null) {
                Text("Disponible: ${v.versionName}", color = MaterialTheme.colorScheme.primary)
                Button(onClick = { vm.instalarActualizacion() }, enabled = !bajando) {
                    Text(if (bajando) "Bajando…" else "Instalar actualización")
                }
            } else {
                OutlinedButton(onClick = { vm.buscarActualizacion() }) { Text("Buscar actualización") }
            }
        }

        Tarjeta("Privacidad y datos") {
            var bloqueo by remember { mutableStateOf(vm.prefs.bloqueo) }
            val disponible = remember { com.jeffersonbatista.finanzas.MainActivity.puedeBloquear(context) }
            Interruptor(
                "Pedir huella o PIN al abrir",
                if (disponible) "Se vuelve a bloquear tras 1 minuto fuera de la app" else "Configura una huella o un PIN en el teléfono para usarlo",
                bloqueo, disponible,
            ) { bloqueo = it; vm.prefs.bloqueo = it }
            Interruptor(
                "Ocultar montos",
                "También con el ojo de la barra superior",
                com.jeffersonbatista.finanzas.dominio.Privacidad.oculto, true,
            ) { vm.alternarPrivacidad() }
            OutlinedButton(onClick = { vm.exportarCsv { context.startActivity(it) } }) { Text("Exportar movimientos (CSV)") }
        }

        Tarjeta("Topes por quincena") {
            Text("Toca una categoría para cambiar su tope.", style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Arrastrar sobrantes")
                    Text(
                        "Lo que no gastes de un tope se suma al de la quincena siguiente (solo la anterior). Apagado: cada quincena empieza con su tope normal.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                androidx.compose.material3.Switch(
                    checked = config["arrastre_sobrantes"] == "1",
                    onCheckedChange = { vm.guardarConfig("arrastre_sobrantes", if (it) "1" else "0") },
                )
            }
            cats.forEach { c ->
                Row(Modifier.fillMaxWidth().clickable { editandoCat = c }.padding(vertical = 6.dp)) {
                    Text(c.nombre, Modifier.weight(1f))
                    Text(c.topeCentavos?.let { pesos(it, compacto = true) } ?: "Sin tope", color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        Tarjeta("Presupuesto") {
            Presupuesto.CLAVES.forEach { (clave, nombre) ->
                Row(Modifier.fillMaxWidth().clickable { editandoClave = clave }.padding(vertical = 6.dp)) {
                    Text(nombre, Modifier.weight(1f))
                    val v = config[clave]
                    Text(
                        when {
                            v == null -> "—"
                            clave == "tasa_usd_dop" || clave == "dia_aporte_ahorro" -> v
                            else -> aCentavos(v)?.let { pesos(it, compacto = true) } ?: v
                        },
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        Tarjeta("Permisos") {
            Permiso("Notificaciones (alertas y recordatorios)", puedeNotificar(context)) { pedirPermisoNotificaciones() }
            Permiso(
                "Leer notificaciones de PayPal",
                NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName),
            ) { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            Permiso("Alarmas exactas (recordatorios a la hora)", alarmasExactas(context)) {
                if (Build.VERSION.SDK_INT >= 31) {
                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                }
            }
        }

        Tarjeta("Lector de correos con IA") {
            val uso by vm.usoIa.collectAsStateWithLifecycle()
            androidx.compose.runtime.LaunchedEffect(Unit) { vm.cargarUsoIa() }
            val u = uso
            Text(
                "Las reglas leen y clasifican gratis. La IA solo entra con comercios nuevos (una vez cada uno) " +
                    "y con correos del banco de formato desconocido.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when {
                u == null -> Text("Sin datos del servidor.", style = MaterialTheme.typography.bodySmall)
                !u.activa -> Text("Desactivada: falta la clave de la IA en el servidor.", style = MaterialTheme.typography.bodySmall)
                else -> {
                    // Precio de referencia de deepseek-chat: US$0.27 por millón de tokens de entrada y US$1.10 de salida
                    val costo = u.tokensEntradaMes * 0.27 / 1_000_000 + u.tokensSalidaMes * 1.10 / 1_000_000
                    Fila("Consultas este mes", "${u.llamadasMes} (hoy ${u.llamadasHoy})")
                    Fila("Tokens este mes", "${u.tokensEntradaMes + u.tokensSalidaMes}")
                    Fila("Costo aproximado", "US$" + "%.4f".format(costo))
                }
            }
        }

        Tarjeta("Papelera") {
            val borradas by vm.borradas.collectAsStateWithLifecycle()
            if (borradas.isEmpty()) {
                Text("No has borrado ningún movimiento.", style = MaterialTheme.typography.bodySmall)
            } else {
                Text("Toca uno para recuperarlo.", style = MaterialTheme.typography.bodySmall)
                borradas.take(15).forEach { t ->
                    Row(Modifier.fillMaxWidth().clickable { vm.restaurar(t) }.padding(vertical = 6.dp)) {
                        Text("${t.fecha.substring(5)} · ${t.comercio.ifBlank { t.tipo }}", Modifier.weight(1f), maxLines = 1)
                        Text(pesos(t.montoCentavos, t.moneda), color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        Tarjeta("Notificaciones de PayPal recientes") {
            val registro = remember { vm.prefs.registroNotificaciones() }
            if (registro.isEmpty()) {
                Text("Aún no se ha leído ninguna.", style = MaterialTheme.typography.bodySmall)
            } else {
                Text("✓ registrada · ✗ no se entendió el formato", style = MaterialTheme.typography.bodySmall)
                registro.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }

    editandoCat?.let { c ->
        DialogoValor(
            "Tope de ${c.nombre}", centavosEnPesos(c.topeCentavos), "Vacío = sin tope",
            cerrar = { editandoCat = null },
        ) { texto ->
            val tope = if (texto.isBlank()) null else aCentavos(texto) ?: return@DialogoValor false
            vm.guardarCategoria(c.copy(topeCentavos = tope)); true
        }
    }
    editandoClave?.let { clave ->
        DialogoValor(
            Presupuesto.CLAVES[clave] ?: clave, config[clave].orEmpty(), null,
            cerrar = { editandoClave = null },
        ) { texto ->
            if (texto.replace(",", "").toDoubleOrNull() == null) return@DialogoValor false
            vm.guardarConfig(clave, texto.replace(",", "")); true
        }
    }
}

private fun alarmasExactas(context: Context): Boolean =
    Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

@Composable
private fun Permiso(nombre: String, concedido: Boolean, pedir: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(nombre, Modifier.weight(1f))
        if (concedido) Text("Activo", color = MaterialTheme.colorScheme.primary)
        else TextButton(onClick = pedir) { Text("Activar") }
    }
}

@Composable
private fun DialogoValor(titulo: String, inicial: String, ayuda: String?, cerrar: () -> Unit, guardar: (String) -> Boolean) {
    var texto by remember { mutableStateOf(inicial) }
    var error by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = cerrar,
        title = { Text(titulo) },
        text = {
            OutlinedTextField(
                texto, { texto = it; error = false },
                singleLine = true, isError = error,
                supportingText = { Text(if (error) "Número no válido" else ayuda.orEmpty()) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        },
        confirmButton = { TextButton(onClick = { if (guardar(texto.trim())) cerrar() else error = true }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
    )
}

@Composable
private fun Interruptor(titulo: String, detalle: String, activo: Boolean, habilitado: Boolean, cambiar: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(titulo)
            Text(detalle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = activo, onCheckedChange = cambiar, enabled = habilitado)
    }
}
