package com.jeffersonbatista.finanzas.ui.mascota

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffersonbatista.finanzas.dominio.Animo
import com.jeffersonbatista.finanzas.dominio.EstadoMascota
import com.jeffersonbatista.finanzas.dominio.Etapa
import com.jeffersonbatista.finanzas.dominio.EventoMascota
import com.jeffersonbatista.finanzas.dominio.Mascota
import com.jeffersonbatista.finanzas.dominio.TipoEvento
import com.jeffersonbatista.finanzas.ui.AppViewModel
import com.jeffersonbatista.finanzas.ui.pantallas.DialogoApp
import com.jeffersonbatista.finanzas.ui.pantallas.fechaCorta
import com.jeffersonbatista.finanzas.ui.tema.ColoresNivel
import com.jeffersonbatista.finanzas.ui.tema.vidrio
import kotlinx.coroutines.delay
import kotlin.math.floor
import kotlin.math.min

private val COMIDAS = setOf(TipoEvento.DIA_BIEN, TipoEvento.RACHA, TipoEvento.AHORRO)

/** La mascota arriba del Panel: come si comió desde tu última visita y abre su detalle al tocarla. */
@Composable
fun TarjetaMascota(vm: AppViewModel) {
    val m by vm.mascota.collectAsStateWithLifecycle()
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
            delay(3_200)
            comiendo = false
        }
        vm.prefs.mascotaVistos = mascota.eventos.size
    }
    var detalle by rememberSaveable { mutableStateOf(false) }

    Row(
        Modifier.fillMaxWidth().vidrio(24.dp).clickable { detalle = true }.padding(14.dp).testTag("mascota"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(88.dp).clip(RoundedCornerShape(18.dp)).background(Color(0x14000000))) {
            DragonPixel(mascota, comiendo, Modifier.fillMaxWidth().fillMaxHeight().padding(4.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "${mascota.nombre.ifBlank { if (mascota.etapa == Etapa.HUEVO) "Huevo" else "Tu dragón" }} · Nivel ${mascota.nivel}",
                style = MaterialTheme.typography.titleMedium,
            )
            BarraHambre(mascota.hambre, mascota.animo)
            Text(fraseDe(mascota, nuevos), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    if (detalle) DetalleMascota(mascota) { detalle = false }
    if (mascota.etapa != Etapa.HUEVO && mascota.nombre.isBlank()) DialogoNombre { vm.nombrarMascota(it) }
}

/** Resume lo que le pasó desde tu última visita; si no hay nada, cómo está. */
private fun fraseDe(m: EstadoMascota, nuevos: List<EventoMascota>): String {
    if (nuevos.isEmpty()) return m.frase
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

@Composable
private fun BarraHambre(hambre: Int, animo: Animo) {
    val color = when (animo) {
        Animo.FELIZ -> ColoresNivel.ok
        Animo.BIEN -> ColoresNivel.ok.copy(alpha = 0.75f)
        Animo.HAMBRIENTO -> ColoresNivel.aviso
        Animo.TRISTE -> ColoresNivel.excedido
    }
    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(0x1F000000))) {
        Box(Modifier.fillMaxWidth(hambre / 100f).fillMaxHeight().background(color))
    }
}

/** El dragón en pixel art, con su animación: respira, parpadea, come o está triste. */
@Composable
fun DragonPixel(m: EstadoMascota, comiendo: Boolean, modifier: Modifier = Modifier) {
    var tick by remember { mutableIntStateOf(0) }
    // Se anima un rato al aparecer o al comer y luego queda quieto: así no gasta batería
    // ni impide que la pantalla quede en reposo
    LaunchedEffect(comiendo) {
        repeat(if (comiendo) 16 else 12) {
            delay(if (comiendo) 220 else 450)
            tick++
        }
        tick = 2
    }
    val sprite = Sprites.de(m.etapa)
    val huevo = m.etapa == Etapa.HUEVO
    val triste = m.animo == Animo.TRISTE || m.animo == Animo.HAMBRIENTO
    val modo = when {
        comiendo && !huevo -> if (tick % 2 == 0) Sprites.Modo.COME else Sprites.Modo.NORMAL
        triste -> Sprites.Modo.TRISTE
        tick % 9 == 0 -> Sprites.Modo.PARPADEO
        else -> Sprites.Modo.NORMAL
    }
    val grietas = if (huevo) min(3, m.xp * 4 / Mascota.xpPara(2).coerceAtLeast(1)) else 0
    val dx = if (huevo && grietas >= 2) listOf(0, 1, 0, -1)[tick % 4] else 0
    val dy = if (!huevo && !triste && !comiendo && tick % 2 == 1) 1 else 0
    // La boca, para que la moneda caiga ahí
    val boca = sprite.withIndex().firstNotNullOfOrNull { (y, f) -> f.indexOf('M').takeIf { it >= 0 }?.let { it to y } }

    Canvas(modifier) {
        val px = floor(min(size.width, size.height) / Sprites.LADO)
        val x0 = (size.width - px * Sprites.LADO) / 2
        val y0 = (size.height - px * Sprites.LADO) / 2
        fun pixel(x: Int, y: Int, c: Color) =
            drawRect(c, Offset(x0 + x * px, y0 + y * px), Size(px, px))
        sprite.forEachIndexed { y, fila ->
            fila.forEachIndexed { x, ch ->
                Sprites.color(ch, modo, grietas)?.let { pixel(x + dx, y + dy, it) }
            }
        }
        if (comiendo && boca != null && !huevo) {
            val (bx, by) = boca
            val cy = by - 9 + (tick % 4) * 2
            Sprites.MONEDA.forEachIndexed { y, fila ->
                fila.forEachIndexed { x, ch -> Sprites.color(ch, Sprites.Modo.NORMAL, 0)?.let { pixel(bx + 1 + x, cy + y, it) } }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetalleMascota(m: EstadoMascota, cerrar: () -> Unit) {
    ModalBottomSheet(onDismissRequest = cerrar) {
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    DragonPixel(m, false, Modifier.size(120.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(m.nombre.ifBlank { "Sin nombre" }, style = MaterialTheme.typography.titleLarge)
                        Text("${m.etapa.titulo} · Nivel ${m.nivel}", style = MaterialTheme.typography.bodyMedium)
                        Text("Nació el ${fechaCorta(m.nacio)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                Text("Hambre: ${m.hambre} de 100", style = MaterialTheme.typography.labelLarge)
                BarraHambre(m.hambre, m.animo)
            }
            item {
                Text("XP: ${m.xpEnNivel} de ${m.xpDelNivel} para el nivel ${m.nivel + 1}", style = MaterialTheme.typography.labelLarge)
                Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(0x1F000000))) {
                    Box(Modifier.fillMaxWidth(m.xpEnNivel.toFloat() / m.xpDelNivel).fillMaxHeight().background(Color(0xFFB41E28)))
                }
            }
            item {
                Text(
                    "Come cada día que cierras dentro del límite y en grande cuando cumples el ahorro de la quincena. " +
                        "Si te pasas o la quincena cierra sin ahorro, pasa hambre. Nunca muere y lo que ganó no se pierde.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item { Text("Lo último", style = MaterialTheme.typography.titleMedium) }
            if (m.eventos.isEmpty()) item { Text("Todavía nada. Mañana verás cómo te fue hoy.", style = MaterialTheme.typography.bodyMedium) }
            items(m.eventos.takeLast(30).reversed()) { e ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(fechaCorta(e.fecha), Modifier.padding(top = 1.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(e.texto, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    val efecto = listOfNotNull(
                        e.hambre.takeIf { it != 0 }?.let { if (it > 0) "+$it 🍖" else "$it 🍖" },
                        e.xp.takeIf { it > 0 }?.let { "+$it XP" },
                    ).joinToString(" ")
                    if (efecto.isNotEmpty()) Text(efecto, style = MaterialTheme.typography.bodySmall)
                }
            }
            item { Box(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun DialogoNombre(guardar: (String) -> Unit) {
    var nombre by rememberSaveable { mutableStateOf("") }
    DialogoApp(
        onDismissRequest = {},
        title = { Text("¡El huevo eclosionó!") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Salió un dragón. ¿Cómo se va a llamar?")
                OutlinedTextField(nombre, { nombre = it.take(20) }, singleLine = true, label = { Text("Nombre") })
            }
        },
        confirmButton = { TextButton(onClick = { guardar(nombre) }, enabled = nombre.isNotBlank()) { Text("Listo") } },
    )
}
