package com.jeffersonbatista.finanzas.ui.pantallas

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class Porcion(val etiqueta: String, val valor: Long, val color: Color)

@Composable
private fun progresoAnimado(clave: Any?): Float {
    val a = remember(clave) { Animatable(0f) }
    LaunchedEffect(clave) { a.animateTo(1f, tween(700)) }
    return a.value
}

/** Dona con el total en el centro y leyenda al lado. */
@Composable
fun Dona(porciones: List<Porcion>, centro: String, subtitulo: String, diametro: Dp = 128.dp) {
    val total = porciones.sumOf { it.valor }.coerceAtLeast(1)
    val p = progresoAnimado(porciones.map { it.valor })
    val pista = com.jeffersonbatista.finanzas.ui.tema.Pista
    val anillo: @Composable () -> Unit = {
        Box(Modifier.size(diametro), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(diametro)) {
                val grosor = size.minDimension * 0.16f
                val area = Size(size.width - grosor, size.height - grosor)
                val origen = Offset(grosor / 2, grosor / 2)
                drawArc(pista, 0f, 360f, false, origen, area, style = Stroke(grosor))
                var inicio = -90f
                porciones.forEach { s ->
                    val barrido = 360f * s.valor / total * p
                    if (barrido > 0.5f) {
                        drawArc(s.color, inicio + 1f, barrido - 2f, false, origen, area, style = Stroke(grosor, cap = StrokeCap.Butt))
                    }
                    inicio += barrido
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(centro, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(subtitulo, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    val leyenda: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            porciones.take(7).forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(s.color, CircleShape))
                    Spacer(Modifier.width(6.dp))
                    Text(s.etiqueta, Modifier.weight(1f).padding(end = 6.dp), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("${s.valor * 100 / total} %", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
    // En pantallas angostas la leyenda va debajo: al lado partiría los nombres
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 300.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                anillo()
                leyenda(Modifier.fillMaxWidth())
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                anillo()
                leyenda(Modifier.weight(1f))
            }
        }
    }
}

data class Barra(val etiqueta: String, val valor: Long, val destacada: Boolean = false, val alerta: Boolean = false)

/** Barras verticales con una línea de referencia opcional (por ejemplo, el ingreso). */
@Composable
fun Barras(barras: List<Barra>, referencia: Long? = null, alto: Dp = 140.dp, formato: (Long) -> String) {
    val maximo = (barras.maxOfOrNull { it.valor } ?: 0).coerceAtLeast(referencia ?: 0).coerceAtLeast(1)
    val p = progresoAnimado(barras.map { it.valor })
    val normal = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val fuerte = MaterialTheme.colorScheme.primary
    val alerta = com.jeffersonbatista.finanzas.ui.tema.ColoresNivel.excedido
    val linea = MaterialTheme.colorScheme.onSurfaceVariant
    Column {
        Row(Modifier.fillMaxWidth()) {
            barras.forEach { b ->
                Text(
                    if (b.valor > 0) formato(b.valor) else "",
                    Modifier.weight(1f), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (b.destacada) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        Canvas(Modifier.fillMaxWidth().height(alto).padding(top = 4.dp)) {
            val n = barras.size.coerceAtLeast(1)
            val hueco = size.width / n
            val ancho = hueco * 0.56f
            barras.forEachIndexed { i, b ->
                val h = size.height * b.valor / maximo * p
                drawRoundRect(
                    color = when { b.alerta -> alerta; b.destacada -> fuerte; else -> normal },
                    topLeft = Offset(i * hueco + (hueco - ancho) / 2, size.height - h),
                    size = Size(ancho, h),
                    cornerRadius = CornerRadius(8f, 8f),
                )
            }
            referencia?.takeIf { it > 0 }?.let {
                val y = size.height - size.height * it / maximo
                drawLine(linea, Offset(0f, y), Offset(size.width, y), strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            barras.forEach { b ->
                Text(
                    b.etiqueta, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (b.destacada) FontWeight.SemiBold else FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                )
            }
        }
    }
}

/** Línea del ritmo: gasto acumulado real contra el ritmo parejo ideal. */
@Composable
fun LineaRitmo(acumulado: List<Long>, diasTotales: Int, gastable: Long, alto: Dp = 120.dp) {
    val maximo = maxOf(acumulado.maxOrNull() ?: 0, gastable, 1)
    val real = MaterialTheme.colorScheme.primary
    val excedido = com.jeffersonbatista.finanzas.ui.tema.ColoresNivel.excedido
    val ideal = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.fillMaxWidth().height(alto)) {
        val paso = size.width / (diasTotales - 1).coerceAtLeast(1)
        fun y(v: Long) = size.height - size.height * v / maximo
        drawLine(ideal, Offset(0f, size.height), Offset(size.width, y(gastable)), strokeWidth = 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
        for (i in 1 until acumulado.size) {
            val encima = acumulado[i] > gastable * (i + 1) / diasTotales
            drawLine(
                if (encima) excedido else real,
                Offset((i - 1) * paso, y(acumulado[i - 1])), Offset(i * paso, y(acumulado[i])),
                strokeWidth = 7f, cap = StrokeCap.Round,
            )
        }
        acumulado.lastOrNull()?.let { drawCircle(real, 9f, Offset((acumulado.size - 1) * paso, y(it))) }
    }
}
