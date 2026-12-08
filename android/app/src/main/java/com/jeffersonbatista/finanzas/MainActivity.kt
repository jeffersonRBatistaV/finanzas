package com.jeffersonbatista.finanzas

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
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
    Destino("movimientos", "Movimientos", Icons.Filled.ReceiptLong),
    Destino("analisis", "Análisis", Icons.Filled.Insights),
    Destino("plan", "Plan", Icons.Filled.CreditCard),
    Destino("ajustes", "Ajustes", Icons.Filled.Settings),
)

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    private val destinoPedido = MutableStateFlow<String?>(null)

    private val permisoNotif = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        destinoPedido.value = intent.getStringExtra(EXTRA_DESTINO)
        if (Build.VERSION.SDK_INT >= 33 && savedInstanceState == null) {
            permisoNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            TemaFinanzas {
                App(vm, destinoPedido) {
                    if (Build.VERSION.SDK_INT >= 33) permisoNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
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
    }

    companion object {
        const val EXTRA_DESTINO = "destino"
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

    LaunchedEffect(mensaje) {
        mensaje?.let { snack.showSnackbar(it); vm.mensajeVisto() }
    }
    LaunchedEffect(pedido) {
        pedido?.let {
            if (it == com.jeffersonbatista.finanzas.actualizacion.Actualizador.DESTINO) {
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
                title = { Text(DESTINOS.firstOrNull { it.ruta == ruta }?.nombre ?: "Finanzas") },
                actions = { IconButton(onClick = { vm.sincronizarAhora() }) { Icon(Icons.Filled.Sync, "Sincronizar") } },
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
