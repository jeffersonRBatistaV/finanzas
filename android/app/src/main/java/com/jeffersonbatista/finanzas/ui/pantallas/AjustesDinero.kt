package com.jeffersonbatista.finanzas.ui.pantallas

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffersonbatista.finanzas.dominio.Calculadora
import com.jeffersonbatista.finanzas.dominio.Compromisos
import com.jeffersonbatista.finanzas.dominio.EstadoMeta
import com.jeffersonbatista.finanzas.dominio.Presupuesto
import com.jeffersonbatista.finanzas.dominio.Simulacion
import com.jeffersonbatista.finanzas.dominio.centavosEnPesos
import com.jeffersonbatista.finanzas.dominio.pesosEnteros
import com.jeffersonbatista.finanzas.ui.AppViewModel
import com.jeffersonbatista.finanzas.ui.tema.ColoresNivel
import com.jeffersonbatista.finanzas.ui.tema.vidrio

/**
 * Lo que se está probando con las barras y aún no se guarda: valores de configuración
 * (como se guardan, en pesos) y aportes mensuales por meta (en centavos).
 */
class Borrador(val valores: SnapshotStateMap<String, String>, val aportes: SnapshotStateMap<String, Long>) {
    val hayCambios: Boolean get() = valores.isNotEmpty() || aportes.isNotEmpty()
    fun descartar() { valores.clear(); aportes.clear() }
}

/** Lo que se aparta cada mes con los valores del borrador encima de los guardados. */
fun simulacion(config: Map<String, String>, b: Borrador, metas: List<EstadoMeta>): Simulacion {
    val p = Presupuesto.desde(config + b.valores)
    val ahorro = metas.filter { it.ahorrado < it.meta.metaCentavos }.sumOf { b.aportes[it.meta.id] ?: it.meta.aporteMensualCentavos }
    val fijos = com.jeffersonbatista.finanzas.dominio.PagosFijos.desde(config).filter { it.activo }.sumOf { it.montoCentavos }
    return Simulacion(p.ingreso15, p.ingreso30, p.pagoTarjetaMensual, ahorro, fijos)
}

/** Franja fija arriba de Ajustes: cuánto podrías gastar con lo que estás moviendo. */
@Composable
fun CalculadoraGasto(s: Simulacion, probando: Boolean, modifier: Modifier = Modifier) {
    val r = Calculadora.calcular(s)
    val sinIngresos = s.ingreso15 + s.ingreso30 == 0L
    Column(modifier.fillMaxWidth().vidrio(18.dp).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            if (probando) "Podrías gastar (probando, sin guardar)" else "Podrías gastar",
            style = MaterialTheme.typography.labelLarge,
            color = if (probando) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (sinIngresos) {
            Text("Pon tus ingresos abajo y aquí verás cuánto puedes gastar por día, por quincena y por mes.", style = MaterialTheme.typography.bodyMedium)
            return@Column
        }
        Row(Modifier.fillMaxWidth()) {
            Cifra("Por día", r.dia, Modifier.weight(1f))
            Cifra("Por quincena", r.quincena, Modifier.weight(1f))
            Cifra("Por mes", r.mes, Modifier.weight(1f))
        }
        Text(
            "Al mes: ingresos ${pesosEnteros(s.ingreso15 + s.ingreso30)} − tarjeta ${pesosEnteros(s.pagoTarjeta)} − " +
                "ahorro ${pesosEnteros(s.ahorro)} − pagos fijos ${pesosEnteros(s.pagosFijos)}.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!r.alcanza) {
            Text("No alcanza: te faltan ${pesosEnteros(-r.mes)} al mes.", style = MaterialTheme.typography.bodySmall, color = ColoresNivel.excedido)
        }
    }
}

@Composable
private fun Cifra(nombre: String, centavos: Long, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            // Pesos enteros y en una línea: tres cifras caben lado a lado en pantallas angostas
            pesosEnteros(centavos), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
            color = if (centavos < 0L) ColoresNivel.excedido else MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center,
        )
        Text(nombre, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Ingresos, tarjeta, ahorro y dólar: todo con barras que se prueban antes de guardar. */
@Composable
fun AjustesDinero(vm: AppViewModel, config: Map<String, String>, b: Borrador, metas: List<EstadoMeta>) {
    val guardado = Presupuesto.desde(config)
    val p = Presupuesto.desde(config + b.valores)
    fun monto(clave: String, c: Long) { b.valores[clave] = centavosEnPesos(c).ifBlank { "0" } }
    fun cambiado(clave: String) = clave in b.valores

    Tarjeta("Ingresos") {
        BarraMonto("Cobro del 15", p.ingreso15, { monto("ingreso_quincena_15", it) }, cambiado = cambiado("ingreso_quincena_15"))
        BarraMonto("Cobro del 30", p.ingreso30, { monto("ingreso_quincena_30", it) }, cambiado = cambiado("ingreso_quincena_30"))
    }

    Tarjeta("Tarjeta de crédito") {
        BarraMonto(
            "Pago mensual", p.pagoTarjetaMensual, { monto("pago_tarjeta_mensual", it) },
            base = maxOf(guardado.pagoTarjetaMensual * 3, 50_000_00), detalle = "Se aparta la mitad en cada quincena.",
            cambiado = cambiado("pago_tarjeta_mensual"),
        )
        BarraNumero(
            "Interés anual", p.tasaTarjetaAnual, { b.valores["tasa_tarjeta_anual"] = it.toString() },
            rango = 0.0..100.0, paso = 0.5, formato = { if (it == 0.0) "Sin poner" else "${it.toString().removeSuffix(".0")} %" },
            detalle = "Aparece en tu estado de cuenta.", cambiado = cambiado("tasa_tarjeta_anual"),
        )
    }

    Tarjeta("Ahorro") {
        if (metas.isEmpty()) {
            Text("Crea una meta en la pestaña Metas para apartar ahorro.", style = MaterialTheme.typography.bodySmall)
        }
        metas.forEach { e ->
            val m = e.meta
            val lista = e.ahorrado >= m.metaCentavos
            BarraMonto(
                "Aporte a ${m.nombre}", b.aportes[m.id] ?: m.aporteMensualCentavos, { b.aportes[m.id] = it },
                base = 50_000_00, detalle = if (lista) "Meta alcanzada: ya no se aparta." else "Al mes; la mitad en cada quincena.",
                cambiado = m.id in b.aportes,
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Ahorro automático")
                Text(
                    "Al cobrar, el ahorro de tus metas se anota solo, sin preguntarte. Recuerda moverlo a tu cuenta de ahorro.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = config[Compromisos.AHORRO_AUTOMATICO] == "1",
                onCheckedChange = { vm.guardarConfig(Compromisos.AHORRO_AUTOMATICO, if (it) "1" else "0") },
            )
        }
    }

    Tarjeta("Dólar") {
        BarraNumero(
            "Pesos por cada dólar", p.tasaUsdDop, { b.valores["tasa_usd_dop"] = it.toString() },
            rango = 40.0..100.0, paso = 0.1, formato = { "RD$" + "%.2f".format(it) },
            detalle = "Para convertir tus gastos en dólares.", cambiado = cambiado("tasa_usd_dop"),
        )
    }
}

/** El nombre del dragón, si ya nació. */
@Composable
fun AjustesMascota(vm: AppViewModel) {
    val m by vm.mascota.collectAsStateWithLifecycle()
    val mascota = m ?: return
    var editando by remember { mutableStateOf(false) }
    Tarjeta("Tu dragón") {
        Row(Modifier.fillMaxWidth().clickable { editando = true }.padding(vertical = 6.dp)) {
            Text("Nombre", Modifier.weight(1f))
            Text(mascota.nombre.ifBlank { "Sin nombre" }, color = MaterialTheme.colorScheme.primary)
        }
    }
    if (editando) {
        var texto by remember { mutableStateOf(mascota.nombre) }
        val limpio = texto.trim()
        DialogoApp(
            onDismissRequest = { editando = false },
            title = { Text("Nombre del dragón") },
            text = {
                OutlinedTextField(
                    texto, { texto = it.take(com.jeffersonbatista.finanzas.chat.Acciones.MAX_NOMBRE_MASCOTA) }, singleLine = true, label = { Text("Nombre") }, modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(enabled = limpio.isNotEmpty(), onClick = { vm.nombrarMascota(limpio); editando = false }) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { editando = false }) { Text("Cancelar") } },
        )
    }
}
