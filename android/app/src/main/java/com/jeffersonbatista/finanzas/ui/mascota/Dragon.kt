package com.jeffersonbatista.finanzas.ui.mascota

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import com.jeffersonbatista.finanzas.dominio.Animo
import com.jeffersonbatista.finanzas.dominio.EstadoMascota
import com.jeffersonbatista.finanzas.dominio.Etapa
import com.jeffersonbatista.finanzas.dominio.Mascota
import kotlinx.coroutines.delay
import kotlin.math.floor
import kotlin.math.min

/** Si el 3D falla una vez en este teléfono, se usa el dibujo de píxeles hasta volver a abrir la app. */
private var sin3D by mutableStateOf(false)

/** Grietas que se ven en el huevo (0–3) según lo cerca que está de eclosionar. */
private fun grietasDe(m: EstadoMascota): Int =
    if (m.etapa == Etapa.HUEVO) min(3, m.xp * 4 / Mascota.xpPara(2).coerceAtLeast(1)) else 0

/**
 * La mascota en 3D. [retrato] la encuadra de cerca; [girable] deja girarla con el dedo;
 * [siempre] la mantiene en movimiento. [etapa] y [grietas] permiten mostrar otra etapa al celebrar.
 */
@Composable
fun Dragon(
    m: EstadoMascota, modifier: Modifier = Modifier, comiendo: Boolean = false, fiesta: Boolean = false,
    retrato: Boolean = false, girable: Boolean = false, siempre: Boolean = false,
    etapa: Etapa = m.etapa, grietas: Int = grietasDe(m),
) {
    if (sin3D) {
        DragonPixel(m, comiendo, modifier, etapa)
        return
    }
    var giro by remember { mutableFloatStateOf(0f) }
    val escena = Escena(
        etapa = etapa,
        tristeza = when { fiesta -> 0f; m.animo == Animo.TRISTE -> 1f; m.animo == Animo.HAMBRIENTO -> 0.55f; else -> 0f },
        contento = m.animo == Animo.FELIZ, comiendo = comiendo, fiesta = fiesta, grietas = grietas,
        giro = giro, retrato = retrato, siempre = siempre,
    )
    val dedo = if (!girable) Modifier else Modifier.pointerInput(Unit) {
        detectHorizontalDragGestures { cambio, dx ->
            cambio.consume()
            giro += dx / size.width * 220f
        }
    }
    val nombre = "${m.nombre.ifBlank { "Mascota" }}, ${etapa.titulo.lowercase()}"
    Box(modifier.then(dedo).semantics { contentDescription = nombre }) {
        AndroidView(
            factory = { VistaDragon(it) { sin3D = true } },
            update = { it.escena = escena },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** El dragón en pixel art, con su animación: respira, parpadea, come o está triste. Solo si no hay 3D. */
@Composable
private fun DragonPixel(m: EstadoMascota, comiendo: Boolean, modifier: Modifier, etapa: Etapa) {
    var tick by remember { mutableIntStateOf(0) }
    // Se anima un rato al aparecer o al comer y luego queda quieto: así no gasta batería
    // ni impide que la pantalla quede en reposo
    LaunchedEffect(comiendo) {
        repeat(if (comiendo) 16 else 12) {
            delay(if (comiendo) 220 else 450)
            tick++
        }
        tick = 2
    }
    val sprite = Sprites.de(etapa)
    val huevo = etapa == Etapa.HUEVO
    val triste = m.animo == Animo.TRISTE || m.animo == Animo.HAMBRIENTO
    val modo = when {
        comiendo && !huevo -> if (tick % 2 == 0) Sprites.Modo.COME else Sprites.Modo.NORMAL
        triste -> Sprites.Modo.TRISTE
        tick % 9 == 0 -> Sprites.Modo.PARPADEO
        else -> Sprites.Modo.NORMAL
    }
    val grietas = if (huevo) grietasDe(m) else 0
    val dx = if (huevo && grietas >= 2) listOf(0, 1, 0, -1)[tick % 4] else 0
    val dy = if (!huevo && !triste && !comiendo && tick % 2 == 1) 1 else 0
    // La boca, para que la moneda caiga ahí
    val boca = sprite.withIndex().firstNotNullOfOrNull { (y, f) -> f.indexOf('M').takeIf { it >= 0 }?.let { it to y } }

    Canvas(modifier) {
        val px = floor(min(size.width, size.height) / Sprites.LADO)
        val x0 = (size.width - px * Sprites.LADO) / 2
        val y0 = (size.height - px * Sprites.LADO) / 2
        fun pixel(x: Int, y: Int, c: Color) =
            drawRect(c, Offset(x0 + x * px, y0 + y * px), Size(px, px))
        sprite.forEachIndexed { y, fila ->
            fila.forEachIndexed { x, ch ->
                Sprites.color(ch, modo, grietas)?.let { pixel(x + dx, y + dy, it) }
            }
        }
        if (comiendo && boca != null && !huevo) {
            val (bx, by) = boca
            val cy = by - 9 + (tick % 4) * 2
            Sprites.MONEDA.forEachIndexed { y, fila ->
                fila.forEachIndexed { x, ch -> Sprites.color(ch, Sprites.Modo.NORMAL, 0)?.let { pixel(bx + 1 + x, cy + y, it) } }
            }
        }
    }
}
