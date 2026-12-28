package com.jeffersonbatista.finanzas.ui.mascota

import android.view.WindowManager
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.jeffersonbatista.finanzas.dominio.Celebracion
import com.jeffersonbatista.finanzas.dominio.EstadoMascota
import com.jeffersonbatista.finanzas.dominio.Mascota
import com.jeffersonbatista.finanzas.dominio.TipoCelebracion
import com.jeffersonbatista.finanzas.ui.tema.FondoCaribe
import com.jeffersonbatista.finanzas.ui.tema.Sol
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.random.Random

/** Pantalla completa para los momentos grandes: eclosionó, evolucionó o cumpliste el ahorro. */
@Composable
fun PantallaCelebracion(m: EstadoMascota, c: Celebracion, cerrar: () -> Unit) {
    val soloAhorro = c.tipo == TipoCelebracion.AHORRO
    // Primero se ve como era; un destello, y aparece como es ahora
    var cambio by remember { mutableStateOf(soloAhorro) }
    var comiendo by remember { mutableStateOf(soloAhorro) }
    val destello = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (soloAhorro) {
            delay(3_600)
            comiendo = false
        } else {
            delay(1_900)
            destello.animateTo(1f, tween(350))
            cambio = true
            destello.animateTo(0f, tween(900))
        }
    }
    val quien = m.nombre.ifBlank { "Tu dragón" }
    val titulo = when (c.tipo) {
        TipoCelebracion.ECLOSION -> if (cambio) "¡El huevo eclosionó!" else "Algo se mueve…"
        TipoCelebracion.EVOLUCION -> if (cambio) "¡$quien ya es ${c.ahora.titulo.lowercase()}!" else "$quien está cambiando…"
        TipoCelebracion.AHORRO -> "¡Cumpliste el ahorro!"
    }
    val texto = when {
        !cambio -> ""
        soloAhorro -> (if (m.etapa == com.jeffersonbatista.finanzas.dominio.Etapa.HUEVO) "El huevo está más caliente que nunca." else "$quien comió en grande y quedó lleno.") +
            " +${Mascota.XP_AHORRO} XP"
        c.conAhorro -> "Cumpliste el ahorro de la quincena y llegó al nivel ${m.nivel}."
        else -> "Tus días dentro del límite lo trajeron al nivel ${m.nivel}."
    }

    Dialog(cerrar, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false)) {
        // Sin el velo del sistema: detrás de la barra de estado se vería una franja oscura
        (LocalView.current.parent as? DialogWindowProvider)?.window?.let { v ->
            SideEffect {
                v.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                v.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
                WindowCompat.getInsetsController(v, v.decorView).isAppearanceLightStatusBars = true
            }
        }
        Box(Modifier.fillMaxSize().background(Color(0xFFE9EEF0))) {
            FondoCaribe()
            Canvas(Modifier.fillMaxSize()) {
                val centro = Offset(size.width / 2, size.height * 0.42f)
                drawRect(Brush.radialGradient(listOf(Sol.copy(alpha = 0.75f), Sol.copy(alpha = 0f)), centro, size.width * 0.75f))
            }
            if (cambio) LluviaDeMonedas(Modifier.fillMaxSize())
            Column(
                Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            ) {
                Dragon(
                    m, Modifier.fillMaxWidth().weight(1f, fill = false).height(380.dp), comiendo = comiendo, fiesta = cambio && !comiendo, siempre = true,
                    etapa = if (cambio) c.ahora else c.antes, grietas = if (c.tipo == TipoCelebracion.ECLOSION) 3 else 0,
                )
                Text(titulo, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                Text(texto, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = cerrar, enabled = cambio, modifier = Modifier.alpha(if (cambio) 1f else 0f)) { Text("Continuar") }
            }
            if (destello.value > 0f) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = destello.value)))
        }
    }
}

/** Monedas que caen girando una sola vez. */
@Composable
private fun LluviaDeMonedas(modifier: Modifier) {
    val avance = remember { Animatable(0f) }
    LaunchedEffect(Unit) { avance.animateTo(1f, tween(4_500, easing = androidx.compose.animation.core.LinearEasing)) }
    val monedas = remember {
        val azar = Random(5)
        List(36) { floatArrayOf(azar.nextFloat(), azar.nextFloat() * 0.5f, 0.6f + azar.nextFloat() * 0.6f, azar.nextFloat() * 6f) }
    }
    Canvas(modifier) {
        val r = 9.dp.toPx()
        for ((x, espera, tam, fase) in monedas) {
            val k = (avance.value - espera) / 0.5f
            if (k <= 0f || k >= 1f) continue
            val ancho = r * tam * (0.15f + 0.85f * abs(cos(k * 14f + fase)))
            val centro = Offset(x * size.width, -r + k * (size.height + 2 * r))
            drawOval(Color(0xFFB9811C), Offset(centro.x - ancho, centro.y - r * tam), Size(ancho * 2, r * tam * 2))
            drawOval(Color(0xFFF2C45C), Offset(centro.x - ancho * 0.78f, centro.y - r * tam * 0.78f), Size(ancho * 1.56f, r * tam * 1.56f))
        }
    }
}
