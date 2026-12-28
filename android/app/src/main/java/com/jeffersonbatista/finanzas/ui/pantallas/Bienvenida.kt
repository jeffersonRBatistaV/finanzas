package com.jeffersonbatista.finanzas.ui.pantallas

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import com.jeffersonbatista.finanzas.R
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.jeffersonbatista.finanzas.ui.tema.FondoCaribe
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

    FondoCaribe()
    Surface(Modifier.fillMaxSize(), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground) {
        Column(Modifier.safeDrawingPadding().padding(horizontal = 20.dp)) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 24.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("Sabe cuánto puedes gastar hoy", style = MaterialTheme.typography.headlineMedium)
                    }
                    Image(painterResource(R.drawable.etapa_huevo), null, Modifier.size(104.dp))
                }
                Text(
                    "Tus gastos llegan solos desde el correo del banco. Tú ahorras, y de este huevo saldrá alguien que crece contigo.",
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Tarjeta("Tus cobros") {
                    Text(
                        "Con ellos se aparta tu ahorro y tus pagos, y sale tu límite de cada día.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    CampoMonto(ingreso15, { ingreso15 = it }, "Cobro del 15 (RD$)")
                    CampoMonto(ingreso30, { ingreso30 = it }, "Cobro del 30 (RD$)")
                }
                Tarjeta("Conexión", accion = if (avanzado) null else "Cambiar servidor", alAccionar = { avanzado = true }) {
                    OutlinedTextField(
                        token, { token = it }, label = { Text("Token del servidor") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
                    )
                    if (avanzado) {
                        OutlinedTextField(url, { url = it }, label = { Text("Servidor") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            Button(
                onClick = {
                    mapOf(
                        "ingreso_quincena_15" to ingreso15, "ingreso_quincena_30" to ingreso30,
                    ).forEach { (clave, texto) ->
                        if (aCentavos(texto) != null) vm.guardarConfig(clave, texto.replace(",", ""))
                    }
                    vm.prefs.bienvenidaVista = true
                    if (token.isNotBlank()) vm.guardarServidor(url, token)
                    terminar()
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) { Text("Empezar") }
            TextButton(onClick = { vm.prefs.bienvenidaVista = true; terminar() }, modifier = Modifier.fillMaxWidth()) { Text("Ahora no") }
        }
    }
}
