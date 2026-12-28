package com.jeffersonbatista.finanzas.ui.pantallas

import kotlinx.coroutines.delay
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import com.jeffersonbatista.finanzas.ui.tema.ColoresNivel
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.jeffersonbatista.finanzas.dominio.Quincena
import com.jeffersonbatista.finanzas.ui.AppViewModel
import com.jeffersonbatista.finanzas.ui.tema.Pista
import com.jeffersonbatista.finanzas.ui.tema.vidrio
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Toque corto que confirma que algo quedó hecho. */
fun View.vibrarHecho() {
    performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
}

/** Círculo teñido con un ícono: categorías, tipos y secciones. */
@Composable
fun Medalla(icono: ImageVector, color: Color, tam: Dp = 40.dp) {
    Box(Modifier.size(tam).background(color.copy(alpha = 0.14f), CircleShape), contentAlignment = Alignment.Center) {
        Icon(icono, null, Modifier.size(tam * 0.5f), tint = color)
    }
}

/** Para lo que borra. */
@Composable
fun BotonBorrar() = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)

/** Un aviso de la app: rojo si ya pasó algo malo, ámbar si conviene mirarlo. */
@Composable
fun MedallaAlerta(gravedad: Int) = when (gravedad) {
    0 -> Medalla(Icons.Filled.PriorityHigh, ColoresNivel.excedido)
    1 -> Medalla(Icons.Filled.NotificationsActive, ColoresNivel.aviso)
    else -> Medalla(Icons.Filled.Notifications, MaterialTheme.colorScheme.primary)
}

/** Quincena a la vista, con flechas. No pasa de la actual; tocar el nombre vuelve a ella. */
@Composable
fun SelectorQuincena(q: Quincena, vm: AppViewModel, modifier: Modifier = Modifier) {
    val esActual = q.contiene(LocalDate.now())
    Row(modifier.fillMaxWidth().vidrio(26.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = vm::quincenaAnterior) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Quincena anterior") }
        Column(
            Modifier.weight(1f).clickable(enabled = !esActual, onClickLabel = "Volver a la quincena actual") { vm.quincenaActual() },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(rango(q), style = MaterialTheme.typography.titleSmall, maxLines = 1)
            Text(
                if (esActual) "Quincena actual" else "Toca para volver a hoy",
                style = MaterialTheme.typography.labelSmall,
                color = if (esActual) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            )
        }
        IconButton(onClick = vm::quincenaSiguiente, enabled = !esActual) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Quincena siguiente") }
    }
}

/** Cuando no hay nada que mostrar: qué es esto y qué se puede hacer. */
@Composable
fun EstadoVacio(icono: ImageVector, titulo: String, texto: String, accion: String? = null, alTocar: () -> Unit = {}) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Medalla(icono, MaterialTheme.colorScheme.primary, 64.dp)
        Text(titulo, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(texto, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (accion != null) Button(onClick = alTocar, Modifier.padding(top = 6.dp)) { Text(accion) }
    }
}

/** Mientras se leen los datos: la silueta de las tarjetas, para que nada salte al aparecer. */
@Composable
fun Esqueleto(padding: PaddingValues) {
    Column(
        Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        listOf(140.dp, 280.dp, 180.dp).forEach { alto ->
            Column(Modifier.fillMaxWidth().height(alto).vidrio(24.dp).padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Spacer(Modifier.fillMaxWidth(0.4f).height(14.dp).background(Pista, CircleShape))
                Spacer(Modifier.fillMaxWidth(0.75f).height(14.dp).background(Pista, CircleShape))
            }
        }
    }
}

/** Bajar con el dedo para sincronizar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Refrescable(vm: AppViewModel, arriba: Dp, contenido: @Composable BoxScope.() -> Unit) {
    var girando by remember { mutableStateOf(false) }
    val alcance = rememberCoroutineScope()
    val estado = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = girando,
        onRefresh = {
            girando = true
            alcance.launch {
                try {
                    vm.sincronizarAhora().join()
                    // Si termina al instante, el círculo no se entera del cambio y se queda pegado
                    delay(500)
                } finally { girando = false }
            }
        },
        state = estado,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = estado, isRefreshing = girando, modifier = Modifier.align(Alignment.TopCenter).padding(top = arriba),
                containerColor = MaterialTheme.colorScheme.surface, color = MaterialTheme.colorScheme.primary,
            )
        },
        content = contenido,
    )
}

/** Hoja que sale de abajo, siempre por encima del teclado, con su acción principal fija al pie. Con [cambios], pregunta antes de cerrarse. */
@Composable
fun HojaApp(
    titulo: String, cerrar: () -> Unit, cambios: Boolean = false,
    /** Ocupa el lugar del título cuando ya dice qué es la hoja. */
    encabezado: (@Composable () -> Unit)? = null,
    pie: @Composable () -> Unit, contenido: @Composable () -> Unit,
) {
    var preguntar by remember { mutableStateOf(false) }
    val hayCambios by rememberUpdatedState(cambios)
    val alCerrar by rememberUpdatedState(cerrar)
    val salir = { if (hayCambios) preguntar = true else alCerrar() }
    if (preguntar) {
        DialogoApp(
            onDismissRequest = { preguntar = false },
            title = { Text("¿Descartar lo que escribiste?") },
            text = { Text("Todavía no se ha guardado.") },
            confirmButton = { Button(onClick = { preguntar = false; cerrar() }, colors = BotonBorrar()) { Text("Descartar") } },
            dismissButton = { TextButton(onClick = { preguntar = false }) { Text("Seguir editando") } },
        )
    }
    Dialog(salir, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val subida = remember { Animatable(1f) }
        LaunchedEffect(Unit) { subida.animateTo(0f, tween(260, easing = FastOutSlowInEasing)) }
        Box(
            Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { salir() } }.statusBarsPadding().imePadding(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Surface(
                Modifier.graphicsLayer { translationY = size.height * subida.value }.padding(top = 12.dp).widthIn(max = 560.dp).fillMaxWidth().pointerInput(Unit) { detectTapGestures { } },
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Column(Modifier.librarBotones().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (encabezado != null) Box(Modifier.weight(1f).padding(end = 4.dp)) { encabezado() }
                        else Text(titulo, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        IconButton(onClick = salir) { Icon(Icons.Filled.Close, "Cerrar") }
                    }
                    Box(Modifier.weight(1f, fill = false)) { contenido() }
                    Box(Modifier.fillMaxWidth().padding(top = 10.dp)) { pie() }
                }
            }
        }
    }
}
