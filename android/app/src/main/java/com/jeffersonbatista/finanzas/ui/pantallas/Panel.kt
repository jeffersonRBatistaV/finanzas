package com.jeffersonbatista.finanzas.ui.pantallas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.jeffersonbatista.finanzas.dominio.PagosFijos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffersonbatista.finanzas.dominio.EstadoCategoria
import com.jeffersonbatista.finanzas.dominio.Hallazgo
import com.jeffersonbatista.finanzas.dominio.Tono
import com.jeffersonbatista.finanzas.dominio.pesos
import com.jeffersonbatista.finanzas.notif.Recordatorios
import com.jeffersonbatista.finanzas.ui.AppViewModel
import com.jeffersonbatista.finanzas.ui.tema.ColoresNivel
import com.jeffersonbatista.finanzas.ui.tema.iconoCategoria
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import java.time.LocalDate

@Composable
fun PantallaPanel(vm: AppViewModel, irAMovimientos: () -> Unit, padding: PaddingValues) {
    val r by vm.resumen.collectAsStateWithLifecycle()
    val estado by vm.prefs.estadoSync.collectAsStateWithLifecycle()
    val analisis by vm.analisis.collectAsStateWithLifecycle()
    val limite by vm.limite.collectAsStateWithLifecycle()
    val compromisos by vm.compromisos.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    var detalle by remember { mutableStateOf(false) }
    val resumen = r ?: return

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Tarjeta {
                val l = limite
                val hoyActivo = l != null && l.activo && resumen.quincena.contiene(LocalDate.now())
                val grande = if (hoyActivo) l!!.quedaHoy else resumen.disponible
                Text(
                    when {
                        !hoyActivo -> "Disponible hasta el ${fechaCorta(resumen.quincena.fin.plusDays(1))}"
                        grande < 0L -> "Hoy te pasaste por"
                        grande == 0L -> "Hoy no gastes"
                        else -> "Hoy puedes gastar"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    pesos(if (hoyActivo) kotlin.math.abs(grande) else grande),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = if (grande < 0L) ColoresNivel.excedido else MaterialTheme.colorScheme.onSurface,
                )
                if (hoyActivo && l != null) {
                    Fila("Te quedan hasta el ${fechaCorta(resumen.quincena.fin.plusDays(1))}", pesos(l.libre, compacto = true))
                    if (l.diasRestantes > 1) Fila("Mañana, si hoy no gastas más", pesos(l.limiteManana, compacto = true))
                    if (l.alcancia > 0L) Fila("En tu alcancía", pesos(l.alcancia, compacto = true))
                    if (l.racha > 1) {
                        Text("Llevas ${l.racha} días seguidos dentro del límite", style = MaterialTheme.typography.bodyMedium, color = ColoresNivel.ok)
                    }
                    TextButton(onClick = { detalle = !detalle }) { Text(if (detalle) "Ocultar la cuenta" else "¿De dónde sale?") }
                }
                if (!hoyActivo || detalle) {
                    Fila("Cobro del ${resumen.quincena.diaCobro}", pesos(resumen.ingreso, compacto = true))
                    if (resumen.ingresosExtra > 0) Fila("Otros ingresos", "+" + pesos(resumen.ingresosExtra, compacto = true))
                    if (hoyActivo) {
                        compromisos.filter { it.apartado > 0L }.forEach { Fila(it.titulo, "−" + pesos(it.apartado, compacto = true)) }
                    } else if (resumen.apartado > 0L) {
                        Fila("Ahorro y pagos", "−" + pesos(resumen.apartado, compacto = true))
                    }
                    Fila("Gastado en la quincena", "−" + pesos(resumen.gastado))
                }
                if (resumen.ingreso == 0L) {
                    Text(
                        "Pon tus cobros en Ajustes para saber cuánto puedes gastar cada día.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(estado, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        analisis?.hallazgos?.take(3)?.takeIf { it.isNotEmpty() }?.let { hs ->
            item { Tarjeta("Para tener en cuenta") { hs.forEach { FilaHallazgo(it) } } }
        }
        if (resumen.sinCategoria > 0) {
            item {
                AssistChip(
                    onClick = irAMovimientos,
                    label = { Text("${resumen.sinCategoria} gasto(s) sin categoría") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.HelpOutline, null, Modifier.height(AssistChipDefaults.IconSize)) },
                )
            }
        }
        item {
            Text(
                "Quincena ${fechaCorta(resumen.quincena.inicio)} – ${fechaCorta(resumen.quincena.fin)}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        items(resumen.categorias, key = { it.categoria.id }) { BarraCategoria(it) }
        item {
            Tarjeta("Próximos pagos") {
                Recordatorios.proximosDesde(LocalDate.now(), lista = Recordatorios.lista(PagosFijos.desde(config))).forEach { (cuando, rec) ->
                    Fila(rec.titulo, fechaCorta(cuando.toLocalDate()))
                }
            }
        }
    }
}

@Composable
private fun BarraCategoria(e: EstadoCategoria) {
    val color = ColoresNivel.de(e.nivel)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(iconoCategoria(e.categoria.id), null, Modifier.size(18.dp), tint = color)
                Spacer(Modifier.width(8.dp))
                Text(e.categoria.nombre, style = MaterialTheme.typography.bodyLarge)
            }
            val tope = e.categoria.topeCentavos
            Text(
                if (tope != null) "${pesos(e.gastadoCentavos, compacto = true)} / ${pesos(tope, compacto = true)}"
                else pesos(e.gastadoCentavos, compacto = true),
                style = MaterialTheme.typography.bodyMedium,
                color = if (e.porcentaje != null && e.porcentaje > 100) color else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(4.dp))
        if (e.categoria.topeCentavos != null) {
            LinearProgressIndicator(
                progress = { ((e.porcentaje ?: 0.0) / 100).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = color,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                drawStopIndicator = {},
            )
        } else {
            Text("Sin tope", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.padding(bottom = 4.dp))
    }
}

@Composable
fun FilaHallazgo(h: Hallazgo) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            when (h.tono) { Tono.BUENO -> "●"; Tono.ALERTA -> "●"; Tono.NEUTRO -> "●" },
            color = when (h.tono) { Tono.BUENO -> ColoresNivel.ok; Tono.ALERTA -> ColoresNivel.excedido; Tono.NEUTRO -> ColoresNivel.aviso },
            modifier = Modifier.padding(end = 8.dp),
        )
        Text(h.texto, style = MaterialTheme.typography.bodyMedium)
    }
}
