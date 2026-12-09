package com.jeffersonbatista.finanzas

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.jeffersonbatista.finanzas.sync.Sincronizacion
import com.jeffersonbatista.finanzas.ui.AppViewModel
import com.jeffersonbatista.finanzas.ui.pantallas.DialogoRegistro
import com.jeffersonbatista.finanzas.ui.pantallas.PantallaAjustes
import com.jeffersonbatista.finanzas.ui.pantallas.PantallaAnalisis
import com.jeffersonbatista.finanzas.ui.pantallas.PantallaMovimientos
import com.jeffersonbatista.finanzas.ui.pantallas.PantallaPanel
import com.jeffersonbatista.finanzas.ui.pantallas.PantallaPlan
import com.jeffersonbatista.finanzas.ui.tema.TemaFinanzas
import kotlinx.coroutines.flow.MutableStateFlow

private data class Destino(val ruta: String, val nombre: String, val icono: ImageVector)

private val DESTINOS = listOf(
    Destino("panel", "Panel", Icons.Filled.Dashboard),
    Destino("movimientos", "Lista", Icons.Filled.ReceiptLong),
    Destino("analisis", "Análisis", Icons.Filled.Insights),
    Destino("plan", "Plan", Icons.Filled.CreditCard),
    Destino("ajustes", "Ajustes", Icons.Filled.Settings),
)

class MainActivity : FragmentActivity() {
    private val vm: AppViewModel by viewModels()
    private val destinoPedido = MutableStateFlow<String?>(null)
    private val bloqueada = MutableStateFlow(false)
    private var enSegundoPlanDesde = 0L

    private val permisoNotif = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        destinoPedido.value = intent.getStringExtra(EXTRA_DESTINO)
        if (Build.VERSION.SDK_INT >= 33 && savedInstanceState == null) {
            permisoNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (vm.prefs.bloqueo && savedInstanceState == null) bloqueada.value = true
        setContent {
            TemaFinanzas {
                val cerrada by bloqueada.collectAsStateWithLifecycle()
                var bienvenida by androidx.compose.runtime.remember {
                    androidx.compose.runtime.mutableStateOf(!vm.prefs.configurado && !vm.prefs.bienvenidaVista)
                }
                if (bienvenida) {
                    com.jeffersonbatista.finanzas.ui.pantallas.PantallaBienvenida(vm) { bienvenida = false }
                } else if (cerrada) {
                    PantallaBloqueo { pedirDesbloqueo() }
                } else {
                    App(vm, destinoPedido) {
                        if (Build.VERSION.SDK_INT >= 33) permisoNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    AvisoRecordatorios(vm)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        destinoPedido.value = intent.getStringExtra(EXTRA_DESTINO)
    }

    override fun onResume() {
        super.onResume()
        Sincronizacion.pronto(this)
        if (bloqueada.value) pedirDesbloqueo()
    }

    override fun onStop() {
        super.onStop()
        enSegundoPlanDesde = System.currentTimeMillis()
    }

    override fun onStart() {
        super.onStart()
        // Se vuelve a bloquear si estuvo más de 1 minuto en segundo plano
        if (vm.prefs.bloqueo && enSegundoPlanDesde > 0 && System.currentTimeMillis() - enSegundoPlanDesde > 60_000) {
            bloqueada.value = true
        }
    }

    private var pidiendo = false

    private fun pedirDesbloqueo() {
        if (pidiendo) return
        if (!puedeBloquear(this)) { bloqueada.value = false; return }
        pidiendo = true
        val prompt = BiometricPrompt(
            this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    pidiendo = false
                    bloqueada.value = false
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    pidiendo = false
                }
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Desbloquear Finanzas")
                .setSubtitle("Usa tu huella o el PIN del teléfono")
                .setAllowedAuthenticators(AUTENTICADORES)
                .build(),
        )
    }

    companion object {
        const val EXTRA_DESTINO = "destino"
        const val AUTENTICADORES = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL

        fun puedeBloquear(context: android.content.Context): Boolean =
            BiometricManager.from(context).canAuthenticate(AUTENTICADORES) == BiometricManager.BIOMETRIC_SUCCESS
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun App(vm: AppViewModel, destinoPedido: MutableStateFlow<String?>, pedirPermisoNotif: () -> Unit) {
    val nav = rememberNavController()
    val actual by nav.currentBackStackEntryAsState()
    val ruta = actual?.destination?.route ?: "panel"
    val snack = remember { SnackbarHostState() }
    val mensaje by vm.mensaje.collectAsStateWithLifecycle()
    val pedido by destinoPedido.collectAsStateWithLifecycle()
    val cats by vm.categorias.collectAsStateWithLifecycle()
    var registrando by remember { mutableStateOf(false) }

    fun ir(destino: String) = nav.navigate(destino) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    val borrado by vm.deshacer.collectAsStateWithLifecycle()
    LaunchedEffect(borrado) {
        val t = borrado ?: return@LaunchedEffect
        val r = snack.showSnackbar(
            "Borrado: ${t.comercio.ifBlank { "movimiento" }}",
            actionLabel = "Deshacer",
            duration = androidx.compose.material3.SnackbarDuration.Long,
        )
        if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) vm.restaurar(t)
        vm.deshacerVisto()
    }
    LaunchedEffect(mensaje) {
        mensaje?.let { snack.showSnackbar(it); vm.mensajeVisto() }
    }
    LaunchedEffect(pedido) {
        pedido?.let {
            if (it == "anotar") {
                registrando = true
            } else if (it == com.jeffersonbatista.finanzas.actualizacion.Actualizador.DESTINO) {
                ir("ajustes")
                vm.buscarActualizacion(instalarSiHay = true)
            } else {
                ir(it)
            }
            destinoPedido.value = null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (ruta == "movimientos") "Movimientos" else DESTINOS.firstOrNull { it.ruta == ruta }?.nombre ?: "Finanzas") },
                actions = {
                    val oculto = com.jeffersonbatista.finanzas.dominio.Privacidad.oculto
                    IconButton(onClick = { vm.alternarPrivacidad() }) {
                        Icon(if (oculto) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, if (oculto) "Mostrar montos" else "Ocultar montos")
                    }
                    IconButton(onClick = { vm.sincronizarAhora() }) { Icon(Icons.Filled.Sync, "Sincronizar") }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                DESTINOS.forEach { d ->
                    NavigationBarItem(
                        selected = ruta == d.ruta,
                        onClick = { ir(d.ruta) },
                        icon = { Icon(d.icono, null) },
                        label = { Text(d.nombre, maxLines = 1) },
                    )
                }
            }
        },
        floatingActionButton = {
            if (ruta == "panel" || ruta == "movimientos") {
                FloatingActionButton(onClick = { registrando = true }) { Icon(Icons.Filled.Add, "Anotar") }
            }
        },
        snackbarHost = { SnackbarHost(snack) },
    ) { padding ->
        NavHost(nav, startDestination = "panel") {
            composable("panel") { PantallaPanel(vm, { ir("movimientos") }, padding) }
            composable("movimientos") { PantallaMovimientos(vm, padding) }
            composable("analisis") { PantallaAnalisis(vm, padding) }
            composable("plan") { PantallaPlan(vm, padding) }
            composable("ajustes") { PantallaAjustes(vm, padding, pedirPermisoNotif) }
        }
    }

    if (registrando) {
        DialogoRegistro(cats, cerrar = { registrando = false }) { tipo, monto, fecha, comercio, cat, nota ->
            vm.anotar(tipo, monto, fecha, comercio, cat, nota)
        }
    }
}

@Composable
private fun PantallaBloqueo(desbloquear: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Icon(Icons.Filled.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(8.dp))
                Text("Finanzas está bloqueada", style = MaterialTheme.typography.titleMedium)
                Button(onClick = desbloquear) { Text("Desbloquear") }
            }
        }
    }
}

/** Al abrir la app (ya desbloqueada) muestra los recordatorios de hoy y mañana, una vez por día cada uno. */
@androidx.compose.runtime.Composable
private fun AvisoRecordatorios(vm: AppViewModel) {
    val hoy = java.time.LocalDate.now()
    val pendientes = androidx.compose.runtime.remember {
        com.jeffersonbatista.finanzas.notif.Recordatorios.paraAviso(hoy)
            .filter { (_, r) -> !vm.prefs.yaAvisado("modal-${r.titulo}-$hoy") }
    }
    var visible by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(pendientes.isNotEmpty()) }
    if (!visible) return
    val cerrar = {
        pendientes.forEach { (_, r) -> vm.prefs.marcarAvisado("modal-${r.titulo}-$hoy") }
        visible = false
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = cerrar,
        title = { androidx.compose.material3.Text("Recordatorios") },
        text = {
            androidx.compose.foundation.layout.Column(
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
            ) {
                pendientes.forEach { (fecha, r) ->
                    androidx.compose.foundation.layout.Column {
                        androidx.compose.material3.Text(
                            r.titulo + if (fecha == hoy) "" else " · mañana",
                            style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                        )
                        androidx.compose.material3.Text(
                            r.texto,
                            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = cerrar) { androidx.compose.material3.Text("Entendido") } },
    )
}
