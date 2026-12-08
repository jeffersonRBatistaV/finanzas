package com.jeffersonbatista.finanzas.ui.tema

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.jeffersonbatista.finanzas.dominio.Nivel

private val Verde = Color(0xFF1B6B4A)
private val VerdeClaro = Color(0xFF8ED6B0)
private val Arena = Color(0xFFF6F3EC)

private val Claro = lightColorScheme(
    primary = Verde,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEBDB),
    onPrimaryContainer = Color(0xFF00210F),
    secondary = Color(0xFF4F6358),
    background = Arena,
    surface = Arena,
    surfaceContainer = Color(0xFFEDE9DF),
    surfaceContainerHigh = Color(0xFFE6E2D8),
    error = Color(0xFFB3261E),
)

private val Oscuro = darkColorScheme(
    primary = VerdeClaro,
    onPrimary = Color(0xFF00391F),
    primaryContainer = Color(0xFF005234),
    onPrimaryContainer = Color(0xFFCDEBDB),
    secondary = Color(0xFFB5CCBE),
)

/** Colores fijos para el estado de los topes (no dependen del tema). */
object ColoresNivel {
    val ok = Color(0xFF2E7D5B)
    val aviso = Color(0xFFE0A100)
    val excedido = Color(0xFFC62828)

    fun de(n: Nivel) = when (n) {
        Nivel.OK -> ok
        Nivel.AVISO -> aviso
        Nivel.EXCEDIDO -> excedido
    }
}

@Composable
fun TemaFinanzas(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Oscuro else Claro, content = content)
}
