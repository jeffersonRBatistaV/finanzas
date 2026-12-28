package com.jeffersonbatista.finanzas.ui.tema

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.sp
import com.jeffersonbatista.finanzas.R
import com.jeffersonbatista.finanzas.dominio.Nivel

val Tinta = Color(0xFF16283A)
val TintaSuave = Tinta.copy(alpha = 0.62f)
val Mar = Color(0xFF2E6F9E)
val Sol = Color(0xFFF2C45C)
val Agua = Color(0xFF4EA08C)
val Papel = Color(0xFFF4F7F8)
private val MarPalido = Color(0xFFD3E2EC)

/** Fondo de barras y casillas vacías sobre el vidrio. */
val Pista = Tinta.copy(alpha = 0.10f)

/** Un solo tema, claro. Las superficies de Material son opacas porque son diálogos y menús; el resto es vidrio. */
val EsquemaClaro = lightColorScheme(
    primary = Mar,
    onPrimary = Papel,
    primaryContainer = MarPalido,
    onPrimaryContainer = Tinta,
    inversePrimary = MarPalido,
    secondary = Mar,
    onSecondary = Papel,
    secondaryContainer = MarPalido,
    onSecondaryContainer = Tinta,
    tertiary = Agua,
    onTertiary = Papel,
    tertiaryContainer = Color(0xFFD6E9E3),
    onTertiaryContainer = Tinta,
    background = Color(0xFFE9EEF0),
    onBackground = Tinta,
    surface = Papel,
    onSurface = Tinta,
    surfaceVariant = Color(0xFFE1E8EC),
    onSurfaceVariant = TintaSuave,
    surfaceTint = Mar,
    inverseSurface = Tinta,
    inverseOnSurface = Papel,
    surfaceContainerLowest = Papel,
    surfaceContainerLow = Papel,
    surfaceContainer = Papel,
    surfaceContainerHigh = Papel,
    surfaceContainerHighest = Color(0xFFE1E8EC),
    outline = Tinta.copy(alpha = 0.38f),
    outlineVariant = Tinta.copy(alpha = 0.16f),
    error = Color(0xFFB23A3A),
)

/** Colores fijos para el estado de los topes. */
object ColoresNivel {
    val ok = Color(0xFF2F7D5B)
    val aviso = Color(0xFFB47B12)
    val excedido = Color(0xFFB23A3A)

    fun de(n: Nivel) = when (n) {
        Nivel.OK -> ok
        Nivel.AVISO -> aviso
        Nivel.EXCEDIDO -> excedido
    }
}

@OptIn(ExperimentalTextApi::class)
private fun bricolage(peso: Int, ancho: Float = 100f, optico: Float = 24f) = Font(
    R.font.bricolage_grotesque,
    weight = FontWeight(peso),
    variationSettings = FontVariation.Settings(FontVariation.weight(peso), FontVariation.width(ancho), FontVariation.Setting("opsz", optico)),
)

@OptIn(ExperimentalTextApi::class)
private fun publicSans(peso: Int) = Font(
    R.font.public_sans,
    weight = FontWeight(peso),
    variationSettings = FontVariation.Settings(FontVariation.weight(peso)),
)

val Bricolage = FontFamily(bricolage(500), bricolage(600), bricolage(700))

/**
 * El archivo trae por defecto el corte de cartel (96): sin pedir el tamaño óptico, los números chicos se pegan.
 * Estrecha, como la cifra de un billete: solo para la cifra principal.
 */
val BricolageEstrecha = FontFamily(bricolage(700, 82f, 40f))
private val PublicSans = FontFamily(publicSans(400), publicSans(500), publicSans(600), publicSans(700))

private fun TextStyle.titulo() = copy(fontFamily = Bricolage, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp, lineBreak = LineBreak.Heading)
private fun TextStyle.texto() = copy(fontFamily = PublicSans, letterSpacing = 0.sp, lineBreak = LineBreak.Paragraph)

private val Letras = Typography().let { t ->
    Typography(
        displayLarge = t.displayLarge.titulo(), displayMedium = t.displayMedium.titulo(), displaySmall = t.displaySmall.titulo(),
        headlineLarge = t.headlineLarge.titulo(), headlineMedium = t.headlineMedium.titulo(), headlineSmall = t.headlineSmall.titulo(),
        titleLarge = t.titleLarge.titulo(), titleMedium = t.titleMedium.titulo(), titleSmall = t.titleSmall.titulo(),
        bodyLarge = t.bodyLarge.texto(), bodyMedium = t.bodyMedium.texto(), bodySmall = t.bodySmall.texto(),
        labelLarge = t.labelLarge.texto(), labelMedium = t.labelMedium.texto(), labelSmall = t.labelSmall.texto(),
    )
}

@Composable
fun TemaFinanzas(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = EsquemaClaro, typography = Letras, content = content)
}
