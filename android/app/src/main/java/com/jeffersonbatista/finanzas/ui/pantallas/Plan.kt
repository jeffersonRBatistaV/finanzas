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
    var aportarA by remember { mutableStateOf<String?>(null) }
    var editando by remember { mutableStateOf<com.jeffersonbatista.finanzas.data.local.Meta?>(null) }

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

        val metas by vm.metas.collectAsStateWithLifecycle()
        metas.forEach { e ->
            val m = e.meta
            Tarjeta(m.nombre) {
                Fila("Ahorrado", pesos(e.ahorrado), destacado = true)
                Fila("Meta", pesos(m.metaCentavos, compacto = true))
                LinearProgressIndicator(
                    progress = { (e.porcentaje / 100).toFloat() },
                    modifier = Modifier.fillMaxWidth().height(10.dp),
                    drawStopIndicator = {},
                )
                Text("${e.porcentaje.toInt()}% de la meta", style = MaterialTheme.typography.bodySmall)
                Fila("Aporte mensual", pesos(m.aporteMensualCentavos, compacto = true))
                when {
                    e.mesesRestantes == 0 -> Fila("Estado", "¡Meta alcanzada!")
                    e.fechaEstimada != null -> Fila("Llegas a la meta en", e.fechaEstimada.format(MES_ANIO))
                }
                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { aportarA = m.id }, modifier = Modifier.weight(1f)) { Text("Aportar") }
                    OutlinedButton(onClick = { editando = m; dialogo = "meta" }, modifier = Modifier.weight(1f)) { Text("Editar") }
                }
                aportes.filter { it.metaId == m.id }.take(4)
                    .forEach { Fila(fechaCorta(LocalDate.parse(it.fecha)), pesos(it.montoCentavos)) }
            }
        }
        OutlinedButton(onClick = { editando = null; dialogo = "meta" }, modifier = Modifier.fillMaxWidth()) {
            Text("Nueva meta de ahorro")
        }

        Tarjeta("Aporte automático") {
            val config by vm.config.collectAsStateWithLifecycle()
            val automatico = config["ahorro_automatico"] != "0"
            androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (automatico) "El día ${config["dia_aporte_ahorro"] ?: "15"} de cada mes se registra el aporte de cada meta. Si un mes no aportas, bórralo."
                        else "Desactivado: anota tus aportes a mano.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                androidx.compose.material3.Switch(checked = automatico, onCheckedChange = { vm.guardarConfig("ahorro_automatico", if (it) "1" else "0") })
            }
        }
    }

    aportarA?.let { id ->
        val sugerido = metas.firstOrNull { it.meta.id == id }?.meta?.aporteMensualCentavos ?: 0
        DialogoMonto("Aporte al ahorro", sugerido, cerrar = { aportarA = null }) { monto ->
            vm.aportarAhorro(monto, LocalDate.now(), id)
        }
    }
    when (dialogo) {
        "tarjeta" -> DialogoMonto("Pago a la tarjeta", p.pagoTarjetaMensual, cerrar = { dialogo = null }) { monto ->
            vm.anotar("pago_tarjeta", monto, LocalDate.now(), "Pago tarjeta de crédito", null, "")
        }
        "meta" -> DialogoMeta(editando, metas.size, cerrar = { dialogo = null }, borrar = { vm.borrarMeta(it) }) { nombre, meta, aporte, orden ->
            vm.guardarMeta(editando?.id, nombre, meta, aporte, orden)
        }
    }
}

@Composable
private fun DialogoMeta(
    meta: com.jeffersonbatista.finanzas.data.local.Meta?,
    cantidad: Int,
    cerrar: () -> Unit,
    borrar: (com.jeffersonbatista.finanzas.data.local.Meta) -> Unit,
    guardar: (String, Long, Long, Int) -> Unit,
) {
    var nombre by remember { mutableStateOf(meta?.nombre ?: "") }
    var objetivo by remember { mutableStateOf(meta?.let { (it.metaCentavos / 100).toString() } ?: "") }
    var aporte by remember { mutableStateOf(meta?.let { (it.aporteMensualCentavos / 100).toString() } ?: "") }
    val o = aCentavos(objetivo)
    val a = aCentavos(aporte.ifBlank { "0" })
    AlertDialog(
        onDismissRequest = cerrar,
        title = { Text(if (meta == null) "Nueva meta" else "Editar meta") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.OutlinedTextField(
                    nombre, { nombre = it }, label = { Text("Nombre (viaje, carro, estudios…)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                CampoMonto(objetivo, { objetivo = it }, etiqueta = "Meta (RD$)")
                CampoMonto(aporte, { aporte = it }, etiqueta = "Aporte mensual (RD$)")
                if (meta != null && meta.id != com.jeffersonbatista.finanzas.data.local.META_EMERGENCIA) {
                    TextButton(onClick = { borrar(meta); cerrar() }) {
                        Text("Borrar meta", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = nombre.isNotBlank() && o != null && o > 0 && a != null,
                onClick = { guardar(nombre, o!!, a!!, meta?.orden ?: cantidad); cerrar() },
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
    )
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
