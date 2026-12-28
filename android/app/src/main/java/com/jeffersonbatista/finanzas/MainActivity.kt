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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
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
import com.jeffersonbatista.finanzas.ui.pantallas.TituloBarra
import com.jeffersonbatista.finanzas.ui.pantallas.rango
import androidx.compose.runtime.saveable.rememberSaveable
import com.jeffersonbatista.finanzas.ui.tema.FondoCaribe
import com.jeffersonbatista.finanzas.ui.tema.Mar
import com.jeffersonbatista.finanzas.ui.tema.TemaFinanzas
import com.jeffersonbatista.finanzas.ui.tema.Tinta
import com.jeffersonbatista.finanzas.ui.tema.TintaSuave
import com.jeffersonbatista.finanzas.ui.tema.VidrioBarra
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.flow.MutableStateFlow

private data class Destino(val ruta: String, val nombre: String)

private val DESTINOS = listOf(
    Destino("panel", "Panel"),
    Destino("movimientos", "Movimientos"),
    Destino("plan", "Metas"),
    Destino("chat", "Chat"),
    Destino("ajustes", "Ajustes"),
)

class MainActivity : FragmentActivity() {
    private val vm: AppViewModel by viewModels()
    private val destinoPedido = MutableStateFlow<String?>(null)
    private val bloqueada = MutableStateFlow(false)
    private var enSegundoPlanDesde = 0L

    private val permisoNotif = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // La app es siempre clara, aunque el teléfono esté en modo oscuro
        val claro = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(claro, claro)
        // Al girar el teléfono se vuelve a crear con el mismo intent: no hay que repetir lo pedido
        if (savedInstanceState == null) destinoPedido.value = intent.getStringExtra(EXTRA_DESTINO)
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
        vm.alAbrir()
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
    val limite by vm.limite.collectAsStateWithLifecycle()
    var registrando by rememberSaveable { mutableStateOf(false) }
    var viendoNotificaciones by rememberSaveable { mutableStateOf(false) }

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

    val haze = remember { HazeState() }
    val q by vm.quincena.collectAsStateWithLifecycle()
    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                modifier = Modifier.hazeEffect(haze, VidrioBarra),
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent),
                title = {
                    when (ruta) {
                        "panel" -> TituloBarra("Quincena del ${rango(q)}", rango(q))
                        "analisis" -> TituloBarra("Análisis")
                        "mascota" -> TituloBarra("Mascota")
                        else -> TituloBarra(DESTINOS.firstOrNull { it.ruta == ruta }?.nombre ?: "Finanzas")
                    }
                },
                navigationIcon = {
                    if (ruta == "analisis" || ruta == "mascota") {
                        IconButton(onClick = { ir("panel") }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver al Panel") }
                    }
                },
                actions = {
                    com.jeffersonbatista.finanzas.ui.pantallas.BotonNotificaciones(vm) { viendoNotificaciones = true }
                    val oculto = com.jeffersonbatista.finanzas.dominio.Privacidad.oculto
                    IconButton(onClick = { vm.alternarPrivacidad() }) {
                        Icon(if (oculto) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, if (oculto) "Mostrar montos" else "Ocultar montos")
                    }
                    IconButton(onClick = { vm.sincronizarAhora() }) { Icon(Icons.Filled.Sync, "Sincronizar") }
                },
            )
        },
        bottomBar = { BarraInferior(if (ruta == "analisis" || ruta == "mascota") "panel" else ruta, Modifier.hazeEffect(haze, VidrioBarra)) { ir(it) } },
        floatingActionButton = {
            if (ruta == "panel" || ruta == "movimientos") {
                ExtendedFloatingActionButton(
                    onClick = { registrando = true },
                    shape = CircleShape,
                    containerColor = Tinta,
                    contentColor = Color(0xFFF4F6F2),
                    elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                ) { Text("+ Anotar", fontWeight = FontWeight.SemiBold) }
            }
        },
        snackbarHost = { SnackbarHost(snack) },
    ) { padding ->
        Box(Modifier.fillMaxSize().hazeSource(haze)) {
            FondoCaribe()
            NavHost(nav, startDestination = "panel") {
                composable("panel") { PantallaPanel(vm, { ir(it) }, padding) }
                composable("movimientos") { PantallaMovimientos(vm, padding) }
                composable("analisis") { PantallaAnalisis(vm, padding) }
                composable("mascota") { com.jeffersonbatista.finanzas.ui.mascota.PantallaMascota(vm, padding) }
                composable("plan") { PantallaPlan(vm, padding) }
                composable("chat") { com.jeffersonbatista.finanzas.ui.pantallas.PantallaChat(vm, padding) }
                composable("ajustes") { PantallaAjustes(vm, padding, pedirPermisoNotif) }
            }
        }
    }

    // Solo sobre el Panel, que no abre diálogos propios: así nunca hay dos encima
    if (ruta == "panel" && !registrando && !viendoNotificaciones) {
        com.jeffersonbatista.finanzas.ui.pantallas.ModalesInicio(vm) { ir(it) }
    }
    if (viendoNotificaciones) {
        com.jeffersonbatista.finanzas.ui.pantallas.HojaNotificaciones(vm, cerrar = { viendoNotificaciones = false }) {
            // Igual que tocar la notificación: "actualizar" y "anotar" tienen su propio camino
            destinoPedido.value = it
        }
    }
    if (registrando) {
        DialogoRegistro(cats, cerrar = { registrando = false }, limite = limite) { tipo, monto, fecha, comercio, cat, nota ->
            vm.anotar(tipo, monto, fecha, comercio, cat, nota)
        }
    }
}

/** Barra de vidrio: solo nombres, con una rayita bajo la pestaña activa. */
@Composable
private fun BarraInferior(activa: String, modifier: Modifier, ir: (String) -> Unit) {
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.9f)))
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(60.dp)) {
            DESTINOS.forEach { d ->
                val es = activa == d.ruta
                Column(
                    Modifier.weight(1f).fillMaxHeight().selectable(selected = es, role = Role.Tab) { ir(d.ruta) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        d.nombre, maxLines = 1, softWrap = false, fontSize = 11.sp, letterSpacing = (-0.3).sp,
                        fontWeight = if (es) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (es) Tinta else TintaSuave,
                    )
                    Box(Modifier.padding(top = 5.dp).size(22.dp, 3.dp).background(if (es) Mar else Color.Transparent, CircleShape))
                }
            }
        }
    }
}

@Composable
private fun PantallaBloqueo(desbloquear: () -> Unit) {
    FondoCaribe()
    Surface(Modifier.fillMaxSize(), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground) {
        Box(contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Icon(Icons.Filled.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(8.dp))
                Text("Finanzas está bloqueada", style = MaterialTheme.typography.titleMedium)
                Button(onClick = desbloquear) { Text("Desbloquear") }
            }
        }
    }
}
