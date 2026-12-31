package com.jeffersonbatista.finanzas.ui.pantallas

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.jeffersonbatista.finanzas.dominio.Calculadora
import com.jeffersonbatista.finanzas.dominio.PagosFijos
import com.jeffersonbatista.finanzas.dominio.pesosEnteros
import com.jeffersonbatista.finanzas.dominio.plural
import com.jeffersonbatista.finanzas.ui.tema.ColoresNivel
import com.jeffersonbatista.finanzas.ui.tema.Mar
import com.jeffersonbatista.finanzas.ui.tema.Tinta
import com.jeffersonbatista.finanzas.ui.tema.vidrio
import com.jeffersonbatista.finanzas.ui.tema.vidrioSol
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
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffersonbatista.finanzas.dominio.pesos
import com.jeffersonbatista.finanzas.notif.puedeNotificar
import com.jeffersonbatista.finanzas.ui.AppViewModel

/** Las secciones de Ajustes y su título. */
val SECCIONES_AJUSTES = mapOf(
    "ajustes/dinero" to "Ingresos y ahorro",
    "ajustes/pagos" to "Pagos fijos",
    "ajustes/categorias" to "Categorías y topes",
    "ajustes/privacidad" to "Privacidad y datos",
    "ajustes/permisos" to "Permisos",
    "ajustes/conexion" to "Conexión",
)

/** Índice de Ajustes: cada línea dice cómo está lo suyo, y lo que falta para que la app funcione va primero. */
@Composable
fun PantallaAjustes(vm: AppViewModel, padding: PaddingValues, abrir: (String) -> Unit) {
    val context = LocalContext.current
    val config by vm.config.collectAsStateWithLifecycle()
    val estado by vm.prefs.estadoSync.collectAsStateWithLifecycle()
    val metas by vm.metas.collectAsStateWithLifecycle()
    val cats by vm.categorias.collectAsStateWithLifecycle()
    val conectado = vm.prefs.configurado
    val permitido = puedeNotificar(context) && alarmasExactas(context)
    val pagos = PagosFijos.desde(config).filter { it.activo }
    val sim = simulacion(config, vm.borrador, metas)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (!conectado) Pendiente(Icons.Filled.CloudOff, "Conecta con tu servidor", "Sin eso no llegan los gastos del banco.") { abrir("ajustes/conexion") }
        if (!permitido) Pendiente(Icons.Filled.NotificationsActive, "Faltan permisos", "Para avisarte a tiempo de topes y pagos.") { abrir("ajustes/permisos") }

        Grupo("Tu dinero") {
            Opcion(
                Icons.Filled.AccountBalanceWallet, ColoresNivel.ok, "Ingresos y ahorro",
                when {
                    vm.borrador.hayCambios -> "Tienes cambios sin guardar"
                    sim.ingreso15 + sim.ingreso30 == 0L -> "Pon tus cobros para calcular tu límite diario"
                    else -> "Podrías gastar ${pesosEnteros(Calculadora.calcular(sim).dia)} al día"
                },
            ) { abrir("ajustes/dinero") }
            Opcion(
                Icons.Filled.EventRepeat, Mar, "Pagos fijos",
                if (pagos.isEmpty()) "Alquiler, servicios, colegio…" else "${plural(pagos.size, "pago", "pagos")}, ${pesosEnteros(pagos.sumOf { it.montoCentavos })} al mes",
            ) { abrir("ajustes/pagos") }
            Opcion(
                Icons.Filled.Category, Color(0xFF7A4E8C), "Categorías y topes",
                "${plural(cats.size, "categoría", "categorías")}, ${cats.count { it.topeCentavos != null }} con tope",
            ) { abrir("ajustes/categorias") }
        }

        Grupo("La app") {
            AjustesMascota(vm)
            Opcion(Icons.Filled.Lock, Tinta, "Privacidad y datos", if (vm.prefs.bloqueo) "Pide huella o PIN al abrir" else "Bloqueo, montos ocultos y papelera") { abrir("ajustes/privacidad") }
            Opcion(Icons.Filled.Notifications, ColoresNivel.aviso, "Permisos", if (permitido) "Todo lo necesario está activo" else "Falta activar alguno") { abrir("ajustes/permisos") }
            Opcion(Icons.Filled.Cloud, Mar, "Conexión", estado) { abrir("ajustes/conexion") }
        }

        Tarjeta("Versión") {
            val nueva by vm.nuevaVersion.collectAsStateWithLifecycle()
            val bajando by vm.actualizando.collectAsStateWithLifecycle()
            Fila("Instalada", vm.actualizador.nombreActual)
            val v = nueva
            if (v != null) {
                Fila("Disponible", v.versionName, destacado = true)
                Button(onClick = { vm.instalarActualizacion() }, enabled = !bajando, modifier = Modifier.fillMaxWidth()) {
                    Text(if (bajando) "Bajando…" else "Instalar actualización")
                }
            } else {
                OutlinedButton(onClick = { vm.buscarActualizacion() }, modifier = Modifier.fillMaxWidth()) { Text("Buscar actualización") }
            }
        }
    }
}

@Composable
fun SeccionAjustes(ruta: String, vm: AppViewModel, padding: PaddingValues, pedirPermisoNotificaciones: () -> Unit) {
    if (ruta == "ajustes/dinero") return SeccionDinero(vm, padding)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding()
            .padding(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        when (ruta) {
            "ajustes/pagos" -> TarjetaPagosFijos(vm)
            "ajustes/categorias" -> TarjetaCategorias(vm)
            "ajustes/privacidad" -> SeccionPrivacidad(vm)
            "ajustes/permisos" -> SeccionPermisos(pedirPermisoNotificaciones)
            else -> SeccionConexion(vm)
        }
    }
}

@Composable
private fun SeccionDinero(vm: AppViewModel, padding: PaddingValues) {
    val config by vm.config.collectAsStateWithLifecycle()
    val metas by vm.metas.collectAsStateWithLifecycle()
    val borrador = vm.borrador
    val vista = LocalView.current
    Column(Modifier.fillMaxSize()) {
        // La calculadora queda fija arriba: se ve mientras mueves cualquier barra
        CalculadoraGasto(
            simulacion(config, borrador, metas), borrador.hayCambios,
            Modifier.padding(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = 8.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)).verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = if (borrador.hayCambios) 8.dp else padding.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) { AjustesDinero(vm, config, borrador, metas) }

        AnimatedVisibility(borrador.hayCambios, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = padding.calculateBottomPadding() + 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { borrador.descartar() }) { Text("Descartar") }
                Button(
                    onClick = {
                        vista.vibrarHecho()
                        vm.guardarAjustes(borrador.valores.toMap(), borrador.aportes.toMap())
                        borrador.descartar()
                    },
                    modifier = Modifier.weight(1f).height(48.dp),
                ) { Text("Guardar cambios", maxLines = 1) }
            }
        }
    }
}

@Composable
private fun SeccionPrivacidad(vm: AppViewModel) {
    val context = LocalContext.current
    Tarjeta("Privacidad") {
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
    }
    Tarjeta("Tus datos") {
        Text("Todos tus movimientos en una hoja de cálculo (CSV).", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = { vm.exportarCsv { context.startActivity(it) } }, modifier = Modifier.fillMaxWidth()) { Text("Exportar movimientos") }
    }
    Tarjeta("Papelera") {
        val borradas by vm.borradas.collectAsStateWithLifecycle()
        if (borradas.isEmpty()) {
            Text("No has borrado ningún movimiento.", style = MaterialTheme.typography.bodySmall)
        } else {
            Text("Toca uno para recuperarlo.", style = MaterialTheme.typography.bodySmall)
            borradas.take(15).forEach { t ->
                Row(Modifier.fillMaxWidth().clickable { vm.restaurar(t) }.padding(vertical = 6.dp)) {
                    Text("${fechaCorta(java.time.LocalDate.parse(t.fecha))}, ${t.comercio.ifBlank { t.tipo }}", Modifier.weight(1f), maxLines = 1)
                    Text(pesos(t.montoCentavos, t.moneda), color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun SeccionPermisos(pedirPermisoNotificaciones: () -> Unit) {
    val context = LocalContext.current
    // Al volver de los ajustes de Android hay que mirar otra vez
    var vuelta by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { vuelta++; onPauseOrDispose { } }
    key(vuelta) {
        Tarjeta {
            Permiso("Notificaciones", "Alertas de topes y recordatorios de pagos", puedeNotificar(context)) { pedirPermisoNotificaciones() }
            Permiso(
                "Leer notificaciones de PayPal", "Registra tus pagos en cuanto avisa",
                NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName),
            ) { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            Permiso("Alarmas exactas", "Recordatorios justo a su hora", alarmasExactas(context)) {
                if (Build.VERSION.SDK_INT >= 31) {
                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                }
            }
        }
    }
}

@Composable
private fun SeccionConexion(vm: AppViewModel) {
    val estado by vm.prefs.estadoSync.collectAsStateWithLifecycle()
    var url by remember { mutableStateOf(vm.prefs.servidor) }
    var token by remember { mutableStateOf("") }
    Tarjeta("Servidor") {
        OutlinedTextField(url, { url = it }, label = { Text("Dirección (https://...)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            token, { token = it },
            label = { Text("Token") },
            supportingText = if (vm.prefs.token.isEmpty()) null else ({ Text("Guardado. Escribe uno nuevo solo para cambiarlo.") }),
            singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
        )
        Text(estado, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = { vm.guardarServidor(url, token); token = "" }, modifier = Modifier.fillMaxWidth()) { Text("Guardar y sincronizar") }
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
                // Precio de referencia de deepseek-v4.1-flash en OpenRouter: US$0.05 por millón de tokens de entrada y US$0.24 de salida
                val costo = u.tokensEntradaMes * 0.05 / 1_000_000 + u.tokensSalidaMes * 0.24 / 1_000_000
                Fila("Consultas este mes", "${u.llamadasMes} (hoy ${u.llamadasHoy})")
                Fila("Tokens este mes", "${u.tokensEntradaMes + u.tokensSalidaMes}")
                Fila("Costo aproximado", "US$" + "%.4f".format(costo))
            }
        }
    }
    Tarjeta("Notificaciones de PayPal recientes") {
        val registro = remember { vm.prefs.registroNotificaciones() }
        if (registro.isEmpty()) {
            Text("Aún no se ha leído ninguna.", style = MaterialTheme.typography.bodySmall)
        } else {
            registro.forEach { Text(it.replaceFirst("✓ ", "Registrada: ").replaceFirst("✗ ", "Sin entender: "), style = MaterialTheme.typography.bodySmall) }
        }
    }
}

private fun alarmasExactas(context: Context): Boolean =
    Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

@Composable
private fun Permiso(nombre: String, detalle: String, concedido: Boolean, pedir: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(nombre, style = MaterialTheme.typography.bodyLarge)
            Text(detalle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (concedido) Icon(Icons.Filled.CheckCircle, "Activo", tint = ColoresNivel.ok)
        else FilledTonalButton(onClick = pedir) { Text("Activar") }
    }
}

/** Varias opciones en una misma lámina de vidrio. */
@Composable
private fun Grupo(titulo: String, contenido: @Composable () -> Unit) {
    Column {
        Text(titulo, Modifier.padding(start = 6.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.fillMaxWidth().vidrio().padding(vertical = 6.dp)) { contenido() }
    }
}

@Composable
fun Opcion(icono: ImageVector, color: Color, titulo: String, detalle: String, alTocar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = alTocar).padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Medalla(icono, color)
        Column(Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(detalle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Algo que falta para que la app haga su trabajo. */
@Composable
private fun Pendiente(icono: ImageVector, titulo: String, detalle: String, alTocar: () -> Unit) {
    Box(Modifier.fillMaxWidth().vidrioSol(20.dp)) { Opcion(icono, Tinta, titulo, detalle, alTocar) }
}

@Composable
private fun Interruptor(titulo: String, detalle: String, activo: Boolean, habilitado: Boolean, cambiar: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 14.dp)) {
            Text(titulo, style = MaterialTheme.typography.bodyLarge)
            Text(detalle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = activo, onCheckedChange = cambiar, enabled = habilitado)
    }
}
