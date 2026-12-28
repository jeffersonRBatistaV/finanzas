package com.jeffersonbatista.finanzas.ui.pantallas

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.jeffersonbatista.finanzas.dominio.AlertaInicio
import com.jeffersonbatista.finanzas.dominio.AlertasInicio
import com.jeffersonbatista.finanzas.dominio.Cierre
import com.jeffersonbatista.finanzas.dominio.Compromiso
import com.jeffersonbatista.finanzas.dominio.Compromisos
import com.jeffersonbatista.finanzas.dominio.RespuestaCompromiso
import com.jeffersonbatista.finanzas.dominio.TipoCompromiso
import com.jeffersonbatista.finanzas.dominio.pesos
import com.jeffersonbatista.finanzas.ui.AppViewModel
import com.jeffersonbatista.finanzas.ui.ModalInicio

/** Lo que debe verse al abrir la app, de a uno: primero lo que hay que confirmar y luego lo que pasó. */
@Composable
fun ModalesInicio(vm: AppViewModel, ir: (String) -> Unit) {
    val modal by vm.modal.collectAsStateWithLifecycle()
    when (val m = modal) {
        is ModalInicio.Pregunta ->
            if (m.compromiso.tipo == TipoCompromiso.AHORRO) ModalAhorro(m.compromiso, m.respuesta, vm) else ModalPago(m.compromiso, vm)
        is ModalInicio.FinQuincena -> ModalCierre(m.cierre, m.pospuesto, vm)
        is ModalInicio.Alertas -> ModalAlertas(m.lista, vm, ir)
        null -> {}
    }
}

/** Firme a propósito: no se cierra tocando fuera. Se pospone 2 veces; después, o lo moviste o dices por qué no. */
@Composable
private fun ModalAhorro(c: Compromiso, r: RespuestaCompromiso, vm: AppViewModel) {
    var explicando by remember(c.clave) { mutableStateOf(false) }
    var razon by remember(c.clave) { mutableStateOf("") }
    val quedan = Compromisos.MAX_POSPONER - r.pospuesto
    DialogoApp(
        onDismissRequest = {},
        title = { Text(if (explicando) "¿Por qué no pudiste?" else "Primero tu ahorro") },
        text = {
            if (explicando) {
                OutlinedTextField(
                    razon, { razon = it }, label = { Text("Escríbelo en una frase") }, modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("El dinero seguirá apartado: no se suma a lo que puedes gastar.") },
                )
            } else {
                Text("Mueve ${pesos(c.falta, compacto = true)} a tu ahorro. Ya no cuenta en lo que puedes gastar.")
            }
        },
        confirmButton = {
            if (explicando) {
                Button(enabled = razon.trim().length >= Compromisos.RAZON_MINIMA, onClick = { vm.noPude(c, razon.trim()) }) { Text("Guardar") }
            } else {
                Button(onClick = { vm.cumplir(c) }) { Text("Ya lo moví") }
            }
        },
        dismissButton = {
            when {
                explicando -> TextButton(onClick = { explicando = false }) { Text("Volver") }
                quedan > 0 -> TextButton(onClick = { vm.posponer(c) }) { Text(if (quedan == 1) "Más tarde (última vez)" else "Más tarde") }
                else -> TextButton(onClick = { explicando = true }) { Text("No pude") }
            }
        },
    )
}

@Composable
private fun ModalPago(c: Compromiso, vm: AppViewModel) {
    val tarjeta = c.tipo == TipoCompromiso.TARJETA
    DialogoApp(
        onDismissRequest = { vm.posponer(c) },
        title = { Text(if (tarjeta) "¿Ya pagaste la tarjeta?" else "¿Ya pagaste ${c.titulo.lowercase()}?") },
        text = { Text("Son ${pesos(c.falta, compacto = true)} y la fecha es el ${fechaCorta(c.vence)}.") },
        confirmButton = { Button(onClick = { vm.cumplir(c) }) { Text("Ya lo pagué") } },
        dismissButton = { TextButton(onClick = { vm.posponer(c) }) { Text("Todavía no") } },
    )
}

/** Cómo terminó la quincena. Si sobró dinero, pide mandarlo a la tarjeta o al ahorro antes de que se gaste. */
@Composable
private fun ModalCierre(c: Cierre, pospuesto: Int, vm: AppViewModel) {
    DialogoApp(
        onDismissRequest = { if (!c.pideMover) vm.dejarCierre(c, true) },
        title = { Text(if (c.sobrante < 0L) "Te pasaste esta quincena" else "Así cerró tu quincena") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Del ${rango(c.quincena)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (c.sobrante < 0L) Fila("Gastaste de más", pesos(-c.sobrante, compacto = true), destacado = true)
                else Fila("Te sobraron", pesos(c.sobrante, compacto = true), destacado = true)
                Fila("Días dentro del límite", "${c.diasDentro} de ${c.diasTotales}")
                if (c.compromisos > 0) Fila("Ahorro y pagos cumplidos", "${c.cumplidos} de ${c.compromisos}")
                c.subio?.let { Fila("Subió ${it.categoria.nombre}", "+" + pesos(it.diferencia, compacto = true)) }
                c.bajo?.let { Fila("Bajó ${it.categoria.nombre}", "-" + pesos(-it.diferencia, compacto = true)) }
                if (c.pideMover) {
                    val partes = listOfNotNull(
                        c.aTarjeta.takeIf { it > 0L }?.let { "${pesos(it, compacto = true)} a la tarjeta" },
                        c.aMeta?.let { "${pesos(it.second, compacto = true)} a ${c.nombreMeta}" },
                    ).joinToString(" y ")
                    Text("Manda $partes antes de que se gasten.", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            if (c.pideMover) Button(onClick = { vm.cerrarQuincena(c) }) { Text("Ya lo mandé") }
            else Button(onClick = { vm.dejarCierre(c, true) }) { Text("Entendido") }
        },
        dismissButton = if (c.pideMover) {
            {
                val quedan = pospuesto < Compromisos.MAX_POSPONER
                TextButton(onClick = { vm.dejarCierre(c, !quedan) }) { Text(if (quedan) "Más tarde" else "Ya no lo tengo") }
            }
        } else null,
    )
}

@Composable
private fun ModalAlertas(alertas: List<AlertaInicio>, vm: AppViewModel, ir: (String) -> Unit) {
    val cerrar = { vm.alertasVistas(alertas) }
    DialogoApp(
        onDismissRequest = cerrar,
        title = { Text("Esto pasó") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                alertas.take(AlertasInicio.MAXIMO).forEach { a ->
                    Row(
                        Modifier.fillMaxWidth().clickable { cerrar(); ir(a.destino) }.padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MedallaAlerta(a.gravedad)
                        Column(Modifier.weight(1f)) {
                            Text(a.titulo, style = MaterialTheme.typography.titleSmall)
                            Text(a.texto, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                val mas = alertas.size - AlertasInicio.MAXIMO
                if (mas > 0) Text("Y $mas más.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { Button(onClick = cerrar) { Text("Entendido") } },
    )
}
