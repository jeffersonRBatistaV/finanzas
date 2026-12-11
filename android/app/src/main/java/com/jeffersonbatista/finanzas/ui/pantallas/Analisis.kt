package com.jeffersonbatista.finanzas.ui.pantallas

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffersonbatista.finanzas.dominio.pesos
import com.jeffersonbatista.finanzas.ui.AppViewModel
import com.jeffersonbatista.finanzas.ui.tema.ColoresNivel
import java.time.format.DateTimeFormatter

private val DIA_MES = DateTimeFormatter.ofPattern("d/M", ES)

/** Montos cortos para ejes: 12.5k, 950. */
fun corto(centavos: Long): String {
    if (com.jeffersonbatista.finanzas.dominio.Privacidad.oculto) return "•••"
    val pesos = centavos / 100.0
    return when {
        pesos >= 1_000_000 -> "%.1fM".format(pesos / 1_000_000)
        pesos >= 10_000 -> "%.0fk".format(pesos / 1_000)
        pesos >= 1_000 -> "%.1fk".format(pesos / 1_000)
        else -> "%.0f".format(pesos)
    }
}

@Composable
fun PantallaAnalisis(vm: AppViewModel, padding: PaddingValues) {
    val a by vm.analisis.collectAsStateWithLifecycle()
    val q by vm.quincena.collectAsStateWithLifecycle()
    val limite by vm.limite.collectAsStateWithLifecycle()
    val datos = a ?: return
    val r = datos.resumen
    val indice = r.categorias.mapIndexed { i, e -> e.categoria.id to i }.toMap()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = vm::quincenaAnterior) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Quincena anterior") }
                Text(
                    "${fechaCorta(q.inicio)} – ${fechaCorta(q.fin)}",
                    Modifier.weight(1f).clickable { vm.quincenaActual() },
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                )
                IconButton(onClick = vm::quincenaSiguiente) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Quincena siguiente") }
            }
        }

        item {
            Tarjeta("¿En qué se fue?") {
                val porciones = r.categorias.filter { it.gastadoCentavos > 0 }
                    .sortedByDescending { it.gastadoCentavos }
                    .map { Porcion(it.categoria.nombre, it.gastadoCentavos, colorCategoria(indice[it.categoria.id] ?: 0)) }
                if (porciones.isEmpty()) {
                    Text("Sin gastos en esta quincena.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Dona(porciones, corto(r.gastado), "gastado")
                }
            }
        }

        item {
            Tarjeta("Ritmo de la quincena") {
                val rt = datos.ritmo
                if (rt.gastable <= 0) {
                    Text("Pon tus ingresos en Ajustes para ver el ritmo.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LineaRitmo(datos.acumulado, rt.diasTotales, rt.gastable)
                    Text(
                        "Línea punteada: gasto parejo hasta ${pesos(rt.gastable, compacto = true)}.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (datos.esActual) {
                        limite?.takeIf { it.activo }?.let { l ->
                            Fila("Tu límite de hoy", pesos(l.limiteHoy, compacto = true), destacado = true)
                            if (l.racha > 0) Fila("Días seguidos dentro del límite", "${l.racha}")
                        }
                        Fila("Días que faltan", "${rt.diasRestantes}")
                        Fila("Cierre proyectado", pesos(rt.proyeccion, compacto = true))
                    } else {
                        Fila("Gastado de lo disponible", "${r.gastado * 100 / rt.gastable}%", destacado = true)
                    }
                }
            }
        }

        item {
            Tarjeta("Día a día") {
                val presupuestoDia = if (datos.ritmo.gastable > 0) datos.ritmo.gastable / datos.ritmo.diasTotales else 0L
                CalendarioGasto(q, datos.diario, presupuestoDia)
                Text(
                    if (presupuestoDia > 0) "Verde: por debajo de ${pesos(presupuestoDia, compacto = true)} al día. Rojo: por encima."
                    else "Más intenso = más gasto ese día.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            Tarjeta("Últimas quincenas") {
                Barras(
                    datos.historial.map {
                        Barra(it.quincena.inicio.format(DIA_MES), it.gastado, destacada = it.quincena == q, alerta = it.ingreso > 0 && it.gastado > it.ingreso)
                    },
                    referencia = datos.historial.lastOrNull()?.ingreso,
                    formato = ::corto,
                )
                val conGasto = datos.historial.filter { it.gastado > 0 }
                if (conGasto.size > 1) {
                    Fila("Promedio por quincena", pesos(conGasto.sumOf { it.gastado } / conGasto.size, compacto = true))
                }
            }
        }

        if (datos.comparacion.isNotEmpty()) {
            item {
                Tarjeta("Frente a la quincena pasada") {
                    datos.comparacion.take(6).forEach { c ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(c.categoria.nombre, Modifier.weight(1f))
                            val sube = c.diferencia > 0
                            if (c.diferencia != 0L) {
                                Icon(
                                    if (sube) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown, null,
                                    tint = if (sube) ColoresNivel.excedido else ColoresNivel.ok,
                                )
                            }
                            Text(
                                (if (sube) "+" else "") + pesos(c.diferencia, compacto = true),
                                Modifier.padding(start = 6.dp),
                                color = if (sube) ColoresNivel.excedido else ColoresNivel.ok,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        }

        if (datos.topComercios.isNotEmpty()) {
            item {
                Tarjeta("Dónde más gastas") {
                    datos.topComercios.forEach { c ->
                        Row(Modifier.fillMaxWidth()) {
                            Text(c.nombre, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${c.veces}× · ${pesos(c.total, compacto = true)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        item {
            Tarjeta("Cargos que se repiten cada mes") {
                if (datos.recurrentes.isEmpty()) {
                    Text(
                        "Cuando un comercio te cobre un monto parecido dos meses seguidos, aparecerá aquí (suscripciones, servicios).",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    datos.recurrentes.forEach { rc ->
                        Row(Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)) {
                                Text(rc.comercio, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("Próximo: ${fechaCorta(rc.proxima)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(pesos(rc.montoTipico, compacto = true))
                        }
                    }
                    Fila("Total al mes", pesos(datos.recurrentes.sumOf { it.montoTipico }, compacto = true), destacado = true)
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun CalendarioGasto(q: com.jeffersonbatista.finanzas.dominio.Quincena, diario: Map<java.time.LocalDate, Long>, presupuestoDia: Long) {
    val dias = generateSequence(q.inicio) { it.plusDays(1) }.takeWhile { !it.isAfter(q.fin) }.toList()
    val hoy = java.time.LocalDate.now()
    val maximo = (diario.values.maxOrNull() ?: 0).coerceAtLeast(1)
    val vacio = MaterialTheme.colorScheme.surfaceContainerHigh
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        dias.forEach { d ->
            val g = diario[d] ?: 0
            val color = when {
                d.isAfter(hoy) -> vacio.copy(alpha = 0.4f)
                g <= 0 -> vacio
                presupuestoDia > 0 && g > presupuestoDia -> ColoresNivel.excedido.copy(alpha = (0.35f + 0.65f * g / maximo).coerceAtMost(1f))
                else -> ColoresNivel.ok.copy(alpha = (0.3f + 0.7f * g / maximo).coerceAtMost(1f))
            }
            androidx.compose.foundation.layout.Box(
                Modifier.size(38.dp).background(color, androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "${d.dayOfMonth}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (d == hoy) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}
