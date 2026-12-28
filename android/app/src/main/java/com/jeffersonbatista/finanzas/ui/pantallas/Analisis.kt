package com.jeffersonbatista.finanzas.ui.pantallas

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.graphics.Color
import com.jeffersonbatista.finanzas.dominio.nombreComercio
import com.jeffersonbatista.finanzas.dominio.pesosEnteros
import com.jeffersonbatista.finanzas.dominio.plural
import com.jeffersonbatista.finanzas.ui.tema.colorDeCategoria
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
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material3.Icon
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
        pesos >= 1_000 -> "%.1fk".format(pesos / 1_000).replace(".0k", "k")
        else -> "%.0f".format(pesos)
    }
}

@Composable
fun PantallaAnalisis(vm: AppViewModel, padding: PaddingValues) {
    val a by vm.analisis.collectAsStateWithLifecycle()
    val q by vm.quincena.collectAsStateWithLifecycle()
    val limite by vm.limite.collectAsStateWithLifecycle()
    val datos = a ?: return Esqueleto(padding)
    val r = datos.resumen

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            SelectorQuincena(q, vm)
        }

        item {
            Tarjeta("¿En qué se fue?") {
                val porciones = r.categorias.filter { it.gastadoCentavos > 0 }
                    .sortedByDescending { it.gastadoCentavos }
                    .map { Porcion(it.categoria.nombre, it.gastadoCentavos, colorDeCategoria(it.categoria.id)) }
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
                        "Línea punteada: gasto parejo hasta ${pesosEnteros(rt.gastable)}.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (datos.esActual) {
                        limite?.takeIf { it.activo }?.let { l ->
                            Fila("Tu límite de hoy", pesosEnteros(l.limiteHoy), destacado = true)
                            if (l.racha > 0) Fila("Días seguidos dentro del límite", "${l.racha}")
                        }
                        Fila("Días que faltan", "${rt.diasRestantes}")
                        Fila("Cierre proyectado", pesosEnteros(rt.proyeccion))
                    } else {
                        Fila("Gastado de lo disponible", "${r.gastado * 100 / rt.gastable} %", destacado = true)
                    }
                }
            }
        }

        item {
            Tarjeta("Día a día") {
                val presupuestoDia = if (datos.ritmo.gastable > 0) datos.ritmo.gastable / datos.ritmo.diasTotales else 0L
                CalendarioGasto(q, datos.diario, presupuestoDia)
                Text(
                    if (presupuestoDia > 0) "Verde: por debajo de ${pesosEnteros(presupuestoDia)} al día. Rojo: por encima."
                    else "Más intenso = más gasto ese día.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            Tarjeta("Últimas quincenas") {
                if (datos.historial.none { it.gastado > 0 }) {
                    Text("Todavía no hay gastos en estas quincenas.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else Barras(
                    datos.historial.map {
                        Barra(it.quincena.inicio.format(DIA_MES), it.gastado, destacada = it.quincena == q, alerta = it.ingreso > 0 && it.gastado > it.ingreso)
                    },
                    referencia = datos.historial.lastOrNull()?.ingreso,
                    formato = ::corto,
                )
                val conGasto = datos.historial.filter { it.gastado > 0 }
                if (conGasto.size > 1) {
                    Fila("Promedio por quincena", pesosEnteros(conGasto.sumOf { it.gastado } / conGasto.size))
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
                                (if (sube) "+" else "") + pesosEnteros(c.diferencia),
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
                            Text(nombreComercio(c.nombre), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${pesosEnteros(c.total)}, ${plural(c.veces, "vez", "veces")}", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                Text(nombreComercio(rc.comercio), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("Próximo: ${fechaCorta(rc.proxima)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(pesosEnteros(rc.montoTipico))
                        }
                    }
                    Fila("Total al mes", pesosEnteros(datos.recurrentes.sumOf { it.montoTipico }), destacado = true)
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
    val vacio = com.jeffersonbatista.finanzas.ui.tema.Pista
    // Semanas de lunes a domingo, a todo el ancho
    val semanas = (List<java.time.LocalDate?>(q.inicio.dayOfWeek.value - 1) { null } + dias).chunked(7)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("L", "M", "X", "J", "V", "S", "D").forEach {
                Text(
                    it, Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        semanas.forEach { semana -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { (semana + List(7 - semana.size) { null }).forEach { d ->
            if (d == null) Spacer(Modifier.weight(1f)) else {
            val g = diario[d] ?: 0
            val color = when {
                d.isAfter(hoy) -> vacio.copy(alpha = 0.04f)
                g <= 0 -> vacio
                presupuestoDia > 0 && g > presupuestoDia -> ColoresNivel.excedido.copy(alpha = (0.35f + 0.65f * g / maximo).coerceAtMost(1f))
                else -> ColoresNivel.ok.copy(alpha = (0.3f + 0.7f * g / maximo).coerceAtMost(1f))
            }
            androidx.compose.foundation.layout.Box(
                Modifier.weight(1f).height(38.dp).background(color, androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "${d.dayOfMonth}",
                    // Sobre un color fuerte, el número va en claro
                    color = if (color.alpha > 0.6f) Color.White else MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (d == hoy) FontWeight.Bold else FontWeight.Normal,
                )
            }
        } } } }
    }
}
