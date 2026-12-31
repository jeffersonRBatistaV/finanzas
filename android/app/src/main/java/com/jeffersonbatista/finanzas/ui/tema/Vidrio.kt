package com.jeffersonbatista.finanzas.ui.tema

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Cielo pálido con tres luces difusas. Son degradados radiales y no círculos desenfocados:
 * se ven igual, no cuestan nada y funcionan en cualquier Android.
 */
@Composable
fun FondoCaribe(modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxSize().drawWithCache {
            val cielo = Brush.linearGradient(
                listOf(Color(0xFFDCE7EE), Color(0xFFE9EEF0), Color(0xFFE4EAE2)), Offset.Zero, Offset(size.width, size.height),
            )
            val radio = size.width * 0.85f
            val luces = listOf(
                Mar.copy(alpha = 0.45f) to Offset(size.width * 0.95f, size.height * 0.08f),
                Sol.copy(alpha = 0.55f) to Offset(0f, size.height * 0.48f),
                Agua.copy(alpha = 0.45f) to Offset(size.width, size.height * 0.92f),
            ).map { (color, centro) ->
                Brush.radialGradient(
                    0f to color, 0.45f to color.copy(alpha = color.alpha * 0.5f), 1f to color.copy(alpha = 0f),
                    center = centro, radius = radio,
                ) to centro
            }
            onDrawBehind {
                drawRect(cielo)
                luces.forEach { (pincel, centro) -> drawCircle(pincel, radio, centro) }
            }
        },
    )
}

private val RELLENO = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.62f), Color.White.copy(alpha = 0.32f)))
private val FILO = Color.White.copy(alpha = 0.9f)

/** Panel de vidrio: blanco translúcido con un filo de luz. El fondo ya es difuso: no hace falta desenfocarlo. */
fun Modifier.vidrio(radio: Dp = 20.dp): Modifier {
    val forma = RoundedCornerShape(radio)
    return clip(forma).background(RELLENO).border(1.dp, FILO, forma)
}

/** Vidrio con velo amarillo, para lo que pide atención. */
fun Modifier.vidrioSol(radio: Dp = 16.dp): Modifier {
    val forma = RoundedCornerShape(radio)
    return clip(forma).background(RELLENO).background(Sol.copy(alpha = 0.30f)).border(1.dp, FILO, forma)
}

/** Barras fijas: aquí sí se desenfoca lo que pasa por detrás. Sin soporte (Android 11 o menor), casi opacas. */
val VidrioBarra = HazeStyle(
    backgroundColor = Color(0xFFE9EEF0),
    tint = HazeTint(Color.White.copy(alpha = 0.5f)),
    blurRadius = 18.dp,
    noiseFactor = 0f,
    fallbackTint = HazeTint(Papel.copy(alpha = 0.94f)),
)

/** Grabado de líneas entrelazadas, como el de un billete. El único adorno de la app. */
@Composable
fun Guilloche(modifier: Modifier) {
    Spacer(
        modifier.drawWithCache {
            val radio = size.minDimension / 2
            val lineas = (0 until 14).map { k ->
                val fase = (2 * PI * k / 14).toFloat()
                Path().apply {
                    for (i in 0..360) {
                        val a = (i * PI / 180).toFloat()
                        val r = radio * (0.72f + 0.26f * sin(9 * a + fase) * cos(2 * a))
                        val x = size.width / 2 + r * cos(a)
                        val y = size.height / 2 + r * sin(a)
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                    close()
                }
            }
            val trazo = Stroke(0.8.dp.toPx())
            onDrawBehind { lineas.forEach { drawPath(it, Mar.copy(alpha = 0.35f), style = trazo) } }
        },
    )
}
