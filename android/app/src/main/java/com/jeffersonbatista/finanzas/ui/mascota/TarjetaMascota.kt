package com.jeffersonbatista.finanzas.ui.mascota

import androidx.compose.material3.Button
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.Icon
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffersonbatista.finanzas.dominio.Animo
import com.jeffersonbatista.finanzas.dominio.Celebracion
import com.jeffersonbatista.finanzas.dominio.EstadoMascota
import com.jeffersonbatista.finanzas.dominio.Etapa
import com.jeffersonbatista.finanzas.dominio.EventoMascota
import com.jeffersonbatista.finanzas.dominio.Guia
import com.jeffersonbatista.finanzas.dominio.TipoEvento
import com.jeffersonbatista.finanzas.ui.AppViewModel
import com.jeffersonbatista.finanzas.ui.pantallas.DialogoApp
import com.jeffersonbatista.finanzas.ui.tema.ColoresNivel
import com.jeffersonbatista.finanzas.ui.tema.Pista
import com.jeffersonbatista.finanzas.ui.tema.vidrio
import kotlinx.coroutines.delay

private val COMIDAS = setOf(TipoEvento.DIA_BIEN, TipoEvento.RACHA, TipoEvento.AHORRO)

/** La mascota arriba del Panel: cómo está, qué hacer hoy para que coma y cuánto falta para crecer. */
@Composable
fun TarjetaMascota(vm: AppViewModel, abrir: () -> Unit) {
    val m by vm.mascota.collectAsStateWithLifecycle()
    val guia by vm.guiaMascota.collectAsStateWithLifecycle()
    val modal by vm.modal.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.nacerMascota() }
    val mascota = m ?: return

    // Lo nuevo se calcula una vez al entrar; después queda como visto
    val nuevos = remember(mascota.nacio) {
        val vistos = vm.prefs.mascotaVistos.let { if (it > mascota.eventos.size) 0 else it }
        mascota.eventos.drop(vistos)
    }
    var comiendo by remember { mutableStateOf(nuevos.any { it.tipo in COMIDAS }) }
    LaunchedEffect(mascota.eventos.size) {
        if (comiendo) {
            delay(3_600)
            comiendo = false
        }
        vm.prefs.mascotaVistos = mascota.eventos.size
    }

    Row(
        Modifier.fillMaxWidth().vidrio(24.dp).clickable(onClick = abrir).padding(12.dp).testTag("mascota"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(116.dp).clip(RoundedCornerShape(18.dp)).background(FONDO_DRAGON)) {
            Dragon(mascota, Modifier.fillMaxSize(), comiendo = comiendo && mascota.etapa != Etapa.HUEVO, retrato = true)
        }
        Column(Modifier.weight(1f).padding(end = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                mascota.nombre.ifBlank { if (mascota.etapa == Etapa.HUEVO) "Tu huevo" else "Tu dragón" },
                style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Restaurant, "Comida: ${mascota.hambre} de 100", Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Barra(mascota.hambre / 100f, colorDe(mascota.animo))
            }
            val nuevo = novedad(nuevos)
            Text(
                nuevo ?: guia?.breve.orEmpty(), style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (nuevo != null) FontWeight.SemiBold else FontWeight.Normal,
            )
            guia?.let { g ->
                Text(
                    "Nivel ${mascota.nivel}, faltan ${g.faltaXp} XP para el ${g.nivelSiguiente}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    // Después de los avisos de inicio, para que nunca haya dos encima
    if (modal == null) Momentos(vm, mascota)
}

/** Celebra lo que no has visto y, si acaba de nacer, le pide nombre. */
@Composable
private fun Momentos(vm: AppViewModel, m: EstadoMascota) {
    var pendiente by remember { mutableStateOf<Celebracion?>(null) }
    var revisado by remember { mutableStateOf(false) }
    val ahorro = Guia.ultimoAhorro(m)
    LaunchedEffect(m.etapa, ahorro) {
        val vista = Etapa.entries.getOrNull(vm.prefs.mascotaEtapaVista)
        if (vista == null) {
            // La primera vez se toma como está: lo de antes no se celebra
            vm.prefs.mascotaEtapaVista = m.etapa.ordinal
            vm.prefs.mascotaAhorroVisto = ahorro
        } else {
            delay(500) // da tiempo a que salgan primero los avisos de inicio
            pendiente = Guia.celebracion(m, vista, vm.prefs.mascotaAhorroVisto)
        }
        revisado = true
    }
    val c = pendiente
    if (c != null) {
        PantallaCelebracion(m, c) {
            vm.prefs.mascotaEtapaVista = m.etapa.ordinal
            vm.prefs.mascotaAhorroVisto = ahorro
            pendiente = null
        }
    } else if (revisado && m.etapa != Etapa.HUEVO && m.nombre.isBlank()) {
        DialogoNombre { vm.nombrarMascota(it) }
    }
}

/** Resume lo que le pasó desde tu última visita; null si no hay nada nuevo. */
private fun novedad(nuevos: List<EventoMascota>): String? {
    if (nuevos.isEmpty()) return null
    nuevos.lastOrNull { it.tipo == TipoEvento.NIVEL }?.let { return it.texto }
    val comidas = nuevos.count { it.tipo in COMIDAS }
    val xp = nuevos.sumOf { it.xp }
    val malos = nuevos.filter { it.tipo == TipoEvento.DIA_MAL || it.tipo == TipoEvento.SIN_AHORRO }
    return when {
        nuevos.any { it.tipo == TipoEvento.AHORRO } -> "¡Cumpliste el ahorro y comió en grande! +$xp XP"
        comidas > 0 && malos.isEmpty() -> if (comidas == 1) "Comió desde tu última visita. +$xp XP" else "Comió $comidas veces desde tu última visita. +$xp XP"
        comidas > 0 -> "Comió $comidas veces, pero ${malos.last().texto.replaceFirstChar { it.lowercase() }}."
        else -> "Tiene hambre: ${malos.last().texto.replaceFirstChar { it.lowercase() }}."
    }
}

/** Luz clara detrás: el dragón es negro y la silueta tiene que leerse. */
internal val FONDO_DRAGON = Brush.radialGradient(listOf(Color(0xFFFFFFFF), Color(0x66C9D8E2)))

internal fun colorDe(animo: Animo): Color = when (animo) {
    Animo.FELIZ -> ColoresNivel.ok
    Animo.BIEN -> ColoresNivel.ok.copy(alpha = 0.75f)
    Animo.HAMBRIENTO -> ColoresNivel.aviso
    Animo.TRISTE -> ColoresNivel.excedido
}

@Composable
internal fun Barra(lleno: Float, color: Color) {
    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Pista)) {
        Box(Modifier.fillMaxWidth(lleno.coerceIn(0f, 1f)).fillMaxHeight().background(color))
    }
}

@Composable
private fun DialogoNombre(guardar: (String) -> Unit) {
    var nombre by rememberSaveable { mutableStateOf("") }
    DialogoApp(
        onDismissRequest = {},
        title = { Text("Ponle nombre") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Salió un dragón. ¿Cómo se va a llamar?")
                OutlinedTextField(nombre, { nombre = it.take(20) }, singleLine = true, label = { Text("Nombre") })
            }
        },
        confirmButton = { Button(onClick = { guardar(nombre) }, enabled = nombre.isNotBlank()) { Text("Listo") } },
    )
}
