package com.jeffersonbatista.finanzas.ui.pantallas

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.jeffersonbatista.finanzas.chat.Bloque
import com.jeffersonbatista.finanzas.chat.Markdown
import com.jeffersonbatista.finanzas.chat.Tramo

private val FONDO_CODIGO = Color(0x14000000)

private fun anotado(tramos: List<Tramo>, todoNegrita: Boolean = false): AnnotatedString = buildAnnotatedString {
    tramos.forEach { t ->
        withStyle(
            SpanStyle(
                fontWeight = if (t.negrita || todoNegrita) FontWeight.SemiBold else null,
                fontStyle = if (t.cursiva) FontStyle.Italic else null,
                fontFamily = if (t.codigo) FontFamily.Monospace else null,
                background = if (t.codigo) FONDO_CODIGO else Color.Unspecified,
                textDecoration = if (t.tachado) TextDecoration.LineThrough else null,
            ),
        ) { append(t.texto) }
    }
}

/** Las respuestas de la IA con su formato: títulos, listas, negritas, código y tablas. */
@Composable
fun TextoMarkdown(texto: String, color: Color, modifier: Modifier = Modifier, estilo: TextStyle = MaterialTheme.typography.bodyLarge) {
    val bloques = remember(texto) { Markdown.bloques(texto) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        bloques.forEach { b ->
            when (b) {
                is Bloque.Titulo -> Text(
                    anotado(b.tramos), color = color,
                    style = if (b.nivel <= 2) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                )
                is Bloque.Parrafo -> Text(anotado(b.tramos), color = color, style = estilo)
                is Bloque.Vineta -> Elemento("•", b.sangria, b.tramos, color, estilo)
                is Bloque.Numerada -> Elemento("${b.numero}.", b.sangria, b.tramos, color, estilo)
                is Bloque.Codigo -> Text(
                    b.texto, color = color,
                    style = estilo.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth().background(FONDO_CODIGO, RoundedCornerShape(8.dp)).padding(10.dp),
                )
                is Bloque.Tabla -> Tabla(b, color)
                Bloque.Regla -> Box(Modifier.fillMaxWidth().height(1.dp).background(color.copy(alpha = 0.2f)))
            }
        }
    }
}

@Composable
private fun Elemento(marca: String, sangria: Int, tramos: List<Tramo>, color: Color, estilo: TextStyle) {
    Row(Modifier.padding(start = (12 * sangria).dp)) {
        Text(marca, color = color, style = estilo, modifier = Modifier.width(if (marca == "•") 16.dp else 24.dp))
        Text(anotado(tramos), color = color, style = estilo, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun Tabla(t: Bloque.Tabla, color: Color) {
    val columnas = t.filas.maxOf { it.size }
    Column(Modifier.fillMaxWidth()) {
        t.filas.forEachIndexed { i, fila ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(color.copy(alpha = 0.15f)))
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (0 until columnas).forEach { c ->
                    Text(
                        anotado(fila.getOrElse(c) { emptyList() }, todoNegrita = i == 0), color = color,
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
