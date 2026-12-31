package com.jeffersonbatista.finanzas.ui.pantallas

import androidx.compose.material3.Button
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material3.FilledTonalButton
import androidx.compose.ui.text.font.FontWeight
import com.jeffersonbatista.finanzas.dominio.EstadoMeta
import com.jeffersonbatista.finanzas.dominio.pesosEnteros
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.jeffersonbatista.finanzas.ui.tema.ColoresNivel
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
import com.jeffersonbatista.finanzas.dominio.centavosEnPesos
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
    val metas by vm.metas.collectAsStateWithLifecycle()
    var dialogo by remember { mutableStateOf<String?>(null) }
    var aportarA by remember { mutableStateOf<String?>(null) }
    var editando by remember { mutableStateOf<com.jeffersonbatista.finanzas.data.local.Meta?>(null) }
    val resumen = r ?: return Esqueleto(padding)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (metas.isEmpty()) {
            Tarjeta {
                EstadoVacio(
                    Icons.Filled.Flag, "¿Para qué vas a ahorrar?",
                    "Un viaje, un carro, un fondo de emergencia. Ponle monto y la app aparta su parte cada vez que cobras.", "Crear mi primera meta",
                ) { editando = null; dialogo = "meta" }
            }
        }
        metas.forEach { e ->
            TarjetaMeta(
                e, aportes.filter { it.metaId == e.meta.id }.take(3).map { LocalDate.parse(it.fecha) to it.montoCentavos },
                aportar = { aportarA = e.meta.id }, editar = { editando = e.meta; dialogo = "meta" },
            )
        }
        if (metas.isNotEmpty()) {
            OutlinedButton(onClick = { editando = null; dialogo = "meta" }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Nueva meta") }
            Text(
                "Cada vez que cobras se aparta la mitad del aporte mensual de cada meta, y la app te pide confirmar que lo moviste.",
                Modifier.padding(horizontal = 6.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        val t = resumen.tarjeta
        Tarjeta("Tarjeta de crédito", accion = "Anotar pago", alAccionar = { dialogo = "tarjeta" }) {
            if (t.balanceCorte == null) {
                Text(
                    "Escribe lo que debes hoy según el banco. Desde ahí la app suma tus compras y resta tus pagos.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                if (t.balanceEstimado == 0L) Text("No debes nada", style = MaterialTheme.typography.headlineSmall, color = ColoresNivel.ok)
                else Text(pesos(t.balanceEstimado ?: 0L, compacto = true), style = MaterialTheme.typography.headlineSmall)
                Fila(t.ajustado?.let { "Balance del banco, ${fechaCorta(it)}" } ?: "Balance del último aviso", pesos(t.balanceCorte, compacto = true))
                Fila("Compras desde entonces", "+" + pesos(t.consumidoDesdeCorte, compacto = true))
                Fila("Pagos desde entonces", "-" + pesos(t.pagadoDesdeCorte, compacto = true))
                t.fechaLimite?.let { Fila("Fecha límite", fechaCorta(it)) }
                if (t.balanceEstimado != 0L) Fila("Pago mensual planeado", pesos(p.pagoTarjetaMensual, compacto = true))
                Text(
                    "El banco no avisa por correo de tus pagos, intereses ni cargos. Anota los pagos y ajusta el balance cuando no coincida.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(onClick = { dialogo = "balance" }, modifier = Modifier.fillMaxWidth()) { Text("Ajustar balance") }
        }

        t.balanceEstimado?.takeIf { it > 0L && p.pagoTarjetaMensual > 0L }?.let { TarjetaSalida(it, p, vm) }
    }

    aportarA?.let { id ->
        val sugerido = metas.firstOrNull { it.meta.id == id }?.meta?.aporteMensualCentavos ?: 0L
        DialogoMonto("Aporte al ahorro", sugerido, cerrar = { aportarA = null }) { monto ->
            vm.aportarAhorro(monto, LocalDate.now(), id)
        }
    }
    when (dialogo) {
        "tarjeta" -> DialogoMonto("Pago a la tarjeta", p.pagoTarjetaMensual, cerrar = { dialogo = null }) { monto ->
            vm.anotar("pago_tarjeta", monto, LocalDate.now(), "Pago tarjeta de crédito", null, "")
        }
        "balance" -> DialogoMonto(
            "¿Cuánto debes hoy?", resumen.tarjeta.balanceEstimado ?: 0L, cerrar = { dialogo = null }, permiteCero = true,
        ) { monto -> vm.ajustarBalanceTarjeta(monto) }
        "meta" -> DialogoMeta(editando, metas.size, cerrar = { dialogo = null }, borrar = { vm.borrarMeta(it) }) { nombre, meta, aporte, orden ->
            vm.guardarMeta(editando?.id, nombre, meta, aporte, orden)
        }
    }
}

/** Una meta: cuánto llevas, cuánto falta y cuándo llegas. */
@Composable
private fun TarjetaMeta(e: EstadoMeta, aportes: List<Pair<LocalDate, Long>>, aportar: () -> Unit, editar: () -> Unit) {
    val m = e.meta
    val lista = e.mesesRestantes == 0
    val suave = MaterialTheme.colorScheme.onSurfaceVariant
    Tarjeta(m.nombre, accion = "Editar", alAccionar = editar) {
        Row {
            Text(pesosEnteros(e.ahorrado), Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineMedium, maxLines = 1)
            Text("de ${pesosEnteros(m.metaCentavos)}", Modifier.alignByBaseline().padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium, color = suave, maxLines = 1)
        }
        BarraFina((e.porcentaje / 100).toFloat(), ColoresNivel.ok, alto = 10.dp)
        Row(Modifier.fillMaxWidth()) {
            Text("${e.porcentaje.toInt()} %", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = ColoresNivel.ok)
            if (!lista) Text("Faltan ${pesosEnteros(m.metaCentavos - e.ahorrado)}", style = MaterialTheme.typography.bodySmall, color = suave)
        }
        Text(
            when {
                lista -> "¡Meta alcanzada!"
                m.aporteMensualCentavos == 0L -> "Ponle un aporte mensual para saber cuándo llegas."
                e.fechaEstimada != null -> "Con ${pesosEnteros(m.aporteMensualCentavos)} al mes llegas en ${e.fechaEstimada.format(MES_ANIO)}."
                else -> "Aportas ${pesosEnteros(m.aporteMensualCentavos)} al mes."
            },
            style = MaterialTheme.typography.bodyMedium, fontWeight = if (lista) FontWeight.SemiBold else null,
        )
        if (aportes.isNotEmpty()) {
            Text("Últimos aportes", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelLarge)
            aportes.forEach { (cuando, monto) -> Fila(fechaCorta(cuando), "+" + pesos(monto, compacto = true)) }
        }
        if (!lista) FilledTonalButton(onClick = aportar, modifier = Modifier.fillMaxWidth()) { Text("Aportar") }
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
    var borrando by remember { mutableStateOf(false) }
    if (borrando && meta != null) {
        DialogoApp(
            onDismissRequest = { borrando = false },
            title = { Text("¿Borrar ${meta.nombre}?") },
            text = { Text("Dejará de apartarse dinero para esta meta.") },
            confirmButton = { Button(onClick = { borrar(meta); cerrar() }, colors = BotonBorrar()) { Text("Borrar") } },
            dismissButton = { TextButton(onClick = { borrando = false }) { Text("Cancelar") } },
        )
        return
    }
    DialogoApp(
        onDismissRequest = cerrar,
        title = { Text(if (meta == null) "Nueva meta" else "Editar meta") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.OutlinedTextField(
                    nombre, { nombre = it }, label = { Text("Nombre (viaje, carro, estudios…)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                CampoMonto(objetivo, { objetivo = it }, etiqueta = "Meta (RD$)")
                CampoMonto(aporte, { aporte = it }, etiqueta = "Aporte mensual (RD$)")
                if (meta != null && meta.id != com.jeffersonbatista.finanzas.data.local.META_EMERGENCIA) {
                    TextButton(onClick = { borrando = true }) {
                        Text("Borrar meta", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = nombre.isNotBlank() && o != null && o > 0 && a != null,
                onClick = { guardar(nombre, o!!, a!!, meta?.orden ?: cantidad); cerrar() },
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
    )
}

@Composable
private fun DialogoMonto(titulo: String, sugerido: Long, cerrar: () -> Unit, permiteCero: Boolean = false, guardar: (Long) -> Unit) {
    var texto by remember { mutableStateOf(centavosEnPesos(sugerido)) }
    val monto = aCentavos(texto)
    DialogoApp(
        onDismissRequest = cerrar,
        title = { Text(titulo) },
        text = { CampoMonto(texto, { texto = it }) },
        confirmButton = {
            Button(enabled = monto != null && (monto > 0 || permiteCero), onClick = { guardar(monto!!); cerrar() }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
    )
}
