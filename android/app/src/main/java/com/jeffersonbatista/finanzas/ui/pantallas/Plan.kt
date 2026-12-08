package com.jeffersonbatista.finanzas.ui.pantallas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffersonbatista.finanzas.dominio.aCentavos
import com.jeffersonbatista.finanzas.dominio.pesos
import com.jeffersonbatista.finanzas.ui.AppViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val MES_ANIO = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", ES)

@Composable
fun PantallaPlan(vm: AppViewModel, padding: PaddingValues) {
    val r by vm.resumen.collectAsStateWithLifecycle()
    val p by vm.presupuesto.collectAsStateWithLifecycle()
    val aportes by vm.aportes.collectAsStateWithLifecycle()
    val resumen = r ?: return
    var dialogo by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val t = resumen.tarjeta
        Tarjeta("Tarjeta de crédito") {
            if (t.balanceCorte == null) {
                Text(
                    "Todavía no llega el aviso de corte del banco. Aparecerá aquí cuando el servidor lo lea.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Fila("Balance del último corte", pesos(t.balanceCorte))
                t.fechaLimite?.let { Fila("Fecha límite", fechaCorta(it)) }
                Fila("Pagado desde el corte", pesos(t.pagadoDesdeCorte))
                Fila("Balance estimado", pesos(t.balanceEstimado ?: 0), destacado = true)
                Fila("Pago mensual planeado", pesos(p.pagoTarjetaMensual, compacto = true))
                t.mesesRestantes?.let { m ->
                    Fila("Para liquidarla", if (m == 0) "¡Liquidada!" else "$m mes(es)", destacado = true)
                    if (m > 0) Fila("Fecha estimada", LocalDate.now().plusMonths(m.toLong()).format(MES_ANIO))
                }
            }
            Text(
                "El balance se actualiza solo con el aviso mensual del banco. Anotar un pago es opcional: sirve para ver el balance al día antes del próximo aviso.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = { dialogo = "tarjeta" }, modifier = Modifier.fillMaxWidth()) { Text("Anotar pago (opcional)") }
        }

        val a = resumen.ahorro
        Tarjeta("Fondo de emergencia") {
            Fila("Ahorrado", pesos(a.ahorrado), destacado = true)
            Fila("Meta", pesos(a.meta, compacto = true))
            LinearProgressIndicator(
                progress = { (a.porcentaje / 100).toFloat() },
                modifier = Modifier.fillMaxWidth().height(10.dp),
                drawStopIndicator = {},
            )
            Text("${a.porcentaje.toInt()}% de la meta", style = MaterialTheme.typography.bodySmall)
            Fila("Aporte mensual planeado", pesos(p.aporteAhorroMensual, compacto = true))
            a.fechaEstimada?.let {
                if (a.mesesRestantes == 0) Fila("Estado", "¡Meta alcanzada!")
                else Fila("Llegas a la meta en", it.format(MES_ANIO))
            }
            val config by vm.config.collectAsStateWithLifecycle()
            val automatico = config["ahorro_automatico"] != "0"
            androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Aporte automático")
                    Text(
                        if (automatico) "Se registra solo el día ${config["dia_aporte_ahorro"] ?: "15"} de cada mes. Si un mes no aportas, bórralo."
                        else "Desactivado: anota tus aportes a mano.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                androidx.compose.material3.Switch(checked = automatico, onCheckedChange = { vm.guardarConfig("ahorro_automatico", if (it) "1" else "0") })
            }
            OutlinedButton(onClick = { dialogo = "ahorro" }, modifier = Modifier.fillMaxWidth()) { Text("Anotar aporte extra") }
            aportes.take(6).forEach { Fila(fechaCorta(LocalDate.parse(it.fecha)), pesos(it.montoCentavos)) }
        }
    }

    when (dialogo) {
        "tarjeta" -> DialogoMonto("Pago a la tarjeta", p.pagoTarjetaMensual, cerrar = { dialogo = null }) { monto ->
            vm.anotar("pago_tarjeta", monto, LocalDate.now(), "Pago tarjeta de crédito", null, "")
        }
        "ahorro" -> DialogoMonto("Aporte al ahorro", p.aporteAhorroMensual, cerrar = { dialogo = null }) { monto ->
            vm.aportarAhorro(monto, LocalDate.now())
        }
    }
}

@Composable
private fun DialogoMonto(titulo: String, sugerido: Long, cerrar: () -> Unit, guardar: (Long) -> Unit) {
    var texto by remember { mutableStateOf((sugerido / 100).toString()) }
    val monto = aCentavos(texto)
    AlertDialog(
        onDismissRequest = cerrar,
        title = { Text(titulo) },
        text = { CampoMonto(texto, { texto = it }) },
        confirmButton = {
            TextButton(enabled = monto != null && monto > 0, onClick = { guardar(monto!!); cerrar() }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
    )
}
