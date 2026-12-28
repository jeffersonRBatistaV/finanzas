package com.jeffersonbatista.finanzas.ui.mascota

import com.jeffersonbatista.finanzas.ui.pantallas.Esqueleto
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffersonbatista.finanzas.R
import com.jeffersonbatista.finanzas.dominio.EstadoMascota
import com.jeffersonbatista.finanzas.dominio.Etapa
import com.jeffersonbatista.finanzas.dominio.Guia
import com.jeffersonbatista.finanzas.dominio.GuiaMascota
import com.jeffersonbatista.finanzas.dominio.Mascota
import com.jeffersonbatista.finanzas.ui.AppViewModel
import com.jeffersonbatista.finanzas.ui.pantallas.Tarjeta
import com.jeffersonbatista.finanzas.ui.pantallas.fechaCorta
import com.jeffersonbatista.finanzas.ui.tema.ColoresNivel
import com.jeffersonbatista.finanzas.ui.tema.Pista
import com.jeffersonbatista.finanzas.ui.tema.Tinta

private val ROJO_XP = Color(0xFFB41E28)

/** La mascota en grande: se gira con el dedo y debajo dice qué hacer hoy, cómo sube de nivel y hacia dónde va. */
@Composable
fun PantallaMascota(vm: AppViewModel, padding: PaddingValues) {
    val m by vm.mascota.collectAsStateWithLifecycle()
    val g by vm.guiaMascota.collectAsStateWithLifecycle()
    val mascota = m ?: return Esqueleto(padding)
    val guia = g ?: return Esqueleto(padding)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Dragon(mascota, Modifier.fillMaxWidth().height(320.dp), girable = true, siempre = true)
                Text(mascota.nombre.ifBlank { if (mascota.etapa == Etapa.HUEVO) "Huevo" else "Tu dragón" }, style = MaterialTheme.typography.headlineSmall)
                Text(
                    "${mascota.etapa.titulo} de nivel ${mascota.nivel}, desde el ${fechaCorta(mascota.nacio)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item { TarjetaHoy(mascota, guia) }
        item { TarjetaNivel(mascota, guia) }
        item { TarjetaRacha(mascota, guia) }
        item { TarjetaCamino(mascota, guia) }
        item { TarjetaEventos(mascota) }
    }
}

@Composable
private fun TarjetaHoy(m: EstadoMascota, g: GuiaMascota) = Tarjeta("Hoy") {
    Text("Comida: ${m.hambre} de 100", style = MaterialTheme.typography.labelLarge)
    Barra(m.hambre / 100f, colorDe(m.animo))
    Text(g.hoy, style = MaterialTheme.typography.bodyMedium)
    g.efectoHoy?.let {
        Text("Mañana: $it", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = if (g.vaBien) ColoresNivel.ok else ColoresNivel.excedido)
    }
    g.ahorro?.let {
        Text(it, style = MaterialTheme.typography.bodyMedium, color = if (g.ahorroHecho) ColoresNivel.ok else MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun TarjetaNivel(m: EstadoMascota, g: GuiaMascota) = Tarjeta("Para subir al nivel ${g.nivelSiguiente}") {
    Barra(m.xpEnNivel.toFloat() / m.xpDelNivel, ROJO_XP)
    Text("${m.xpEnNivel} de ${m.xpDelNivel} XP. Faltan ${g.faltaXp}.", style = MaterialTheme.typography.labelLarge)
    g.caminos.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
    Text(
        "Un día dentro del límite da ${Mascota.XP_DIA} XP, ${Mascota.DIAS_RACHA} seguidos dan ${Mascota.XP_RACHA} más y cumplir el ahorro da ${Mascota.XP_AHORRO}. La XP nunca se pierde.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun TarjetaRacha(m: EstadoMascota, g: GuiaMascota) = Tarjeta("Días buenos con ${m.nombre.ifBlank { "tu mascota" }}") {
    Text("${g.racha} seguidos desde que nació", style = MaterialTheme.typography.labelLarge)
    val llenos = Mascota.DIAS_RACHA - g.faltanRacha
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(Mascota.DIAS_RACHA) { i ->
            Box(Modifier.weight(1f).height(12.dp).background(if (i < llenos) ColoresNivel.ok else Pista, CircleShape))
        }
    }
    Text(
        if (g.faltanRacha == 1) "Falta 1 día seguido dentro del límite para el bono de ${Mascota.XP_RACHA} XP."
        else "Faltan ${g.faltanRacha} días seguidos dentro del límite para el bono de ${Mascota.XP_RACHA} XP.",
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun TarjetaCamino(m: EstadoMascota, g: GuiaMascota) = Tarjeta("Su camino") {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Etapa.entries.forEach { e ->
            val llego = e <= m.etapa
            val actual = e == m.etapa
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                // Las que faltan se ven solo como silueta
                Image(
                    painterResource(miniatura(e)), contentDescription = null,
                    modifier = Modifier.size(68.dp).alpha(if (llego) 1f else 0.28f),
                    colorFilter = if (llego) null else ColorFilter.tint(Tinta),
                )
                Text(e.titulo, style = MaterialTheme.typography.labelMedium, fontWeight = if (actual) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center)
                Text(
                    if (actual) "Ahora" else "Nivel ${Mascota.nivelDe(e).coerceAtLeast(1)}",
                    style = MaterialTheme.typography.bodySmall, color = if (actual) ROJO_XP else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    Text(
        g.etapaSiguiente?.let { "Será ${it.titulo.lowercase()} en el nivel ${g.nivelEtapa}: faltan ${g.faltaXpEtapa} XP." } ?: "Llegó a su última etapa. Sigue subiendo de nivel.",
        style = MaterialTheme.typography.bodyMedium,
    )
}

private fun miniatura(e: Etapa): Int = when (e) {
    Etapa.HUEVO -> R.drawable.etapa_huevo
    Etapa.CRIA -> R.drawable.etapa_cria
    Etapa.JOVEN -> R.drawable.etapa_joven
    Etapa.ADULTO -> R.drawable.etapa_adulto
}

@Composable
private fun TarjetaEventos(m: EstadoMascota) = Tarjeta("Lo último") {
    if (m.eventos.isEmpty()) Text("Todavía nada. Mañana verás cómo te fue hoy.", style = MaterialTheme.typography.bodyMedium)
    m.eventos.takeLast(20).reversed().forEach { e ->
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
}
