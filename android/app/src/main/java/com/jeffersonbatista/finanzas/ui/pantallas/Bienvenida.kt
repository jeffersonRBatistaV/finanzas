package com.jeffersonbatista.finanzas.ui.pantallas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.jeffersonbatista.finanzas.dominio.aCentavos
import com.jeffersonbatista.finanzas.ui.AppViewModel

/** Primera vez: conecta con el servidor y pide lo único que la app no puede adivinar (los ingresos). */
@Composable
fun PantallaBienvenida(vm: AppViewModel, terminar: () -> Unit) {
    var token by remember { mutableStateOf("") }
    var url by remember { mutableStateOf(vm.prefs.servidor) }
    var avanzado by remember { mutableStateOf(false) }
    var ingreso15 by remember { mutableStateOf("") }
    var ingreso30 by remember { mutableStateOf("") }
    var apartado15 by remember { mutableStateOf("") }
    var apartado30 by remember { mutableStateOf("") }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Bienvenido a Finanzas", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(
                "Tus gastos del Banco Popular y PayPal llegan solos desde tu correo. Solo necesitas conectarte una vez y decir cuánto cobras.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text("1. Conexión", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                token, { token = it }, label = { Text("Token del servidor") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
            )
            if (avanzado) {
                OutlinedTextField(url, { url = it }, label = { Text("Servidor") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            } else {
                TextButton(onClick = { avanzado = true }) { Text("Cambiar servidor") }
            }

            Text("2. Tus cobros", style = MaterialTheme.typography.titleMedium)
            Text(
                "Lo apartado es lo que separas apenas cobras (tarjeta, ahorro, internet). El resto es lo que puedes gastar.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            CampoMonto(ingreso15, { ingreso15 = it }, "Cobro del 15 (RD$)")
            CampoMonto(apartado15, { apartado15 = it }, "Apartado del cobro del 15 (RD$)")
            CampoMonto(ingreso30, { ingreso30 = it }, "Cobro del 30 (RD$)")
            CampoMonto(apartado30, { apartado30 = it }, "Apartado del cobro del 30 (RD$)")

            Button(
                onClick = {
                    mapOf(
                        "ingreso_quincena_15" to ingreso15, "ingreso_quincena_30" to ingreso30,
                        "apartado_quincena_15" to apartado15, "apartado_quincena_30" to apartado30,
                    ).forEach { (clave, texto) ->
                        if (aCentavos(texto) != null) vm.guardarConfig(clave, texto.replace(",", ""))
                    }
                    vm.prefs.bienvenidaVista = true
                    if (token.isNotBlank()) vm.guardarServidor(url, token)
                    terminar()
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Empezar") }
            TextButton(onClick = { vm.prefs.bienvenidaVista = true; terminar() }, modifier = Modifier.fillMaxWidth()) {
                Text("Ahora no (puedes hacerlo luego en Ajustes)")
            }
        }
    }
}
