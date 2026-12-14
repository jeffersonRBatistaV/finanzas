package com.jeffersonbatista.finanzas.ui.mascota

import androidx.compose.ui.graphics.Color
import com.jeffersonbatista.finanzas.dominio.Etapa

/**
 * Pixel art del dragón, 24×24. Diseño propio: cada carácter es un color de [PALETA] y '.' es vacío.
 * Algunos caracteres cambian según el modo (ver [Sprites.color]):
 * T/Q ojo de arriba y del medio, W brillo del ojo, M boca, d lágrima, 1/2/3 grietas del huevo.
 */
object Sprites {
    const val LADO = 24

    val PALETA: Map<Char, Color> = mapOf(
        'K' to Color(0xFF0A0A0F),
        'L' to Color(0xFF6EAAFF),
        'B' to Color(0xFF22202B),
        'G' to Color(0xFF3E3A4C),
        'V' to Color(0xFF6B6676),
        'R' to Color(0xFFFF2A2A),
        'W' to Color(0xFFFFFFFF),
        'H' to Color(0xFFD8CFBF),
        'w' to Color(0xFF5C1620),
        'x' to Color(0xFF961E28),
        'O' to Color(0xFFE8B83A),
        'E' to Color(0xFF282433),
        'e' to Color(0xFF4B3F57),
        'A' to Color(0xFF464252),
        'a' to Color(0xFFB41E28),
    )

    val HUEVO: List<String> = listOf(
        "........................",
        "........................",
        "........................",
        "..........KKKK..........",
        "........KKEEEEKK........",
        ".......KEEEeEEEEK.......",
        "......KEEEEEEEEeEK......",
        "......KEEEE1EEEEEK......",
        ".....KEEeEE1EEEEEEK.....",
        ".....KEEEEE11EEEeEK.....",
        "....KEEEEEEE1EEEEEEK....",
        "....KEEEEE2E1EEEEEEK....",
        "....KEeEEEE22EEE3EEK....",
        "....KEEEEEEEE2EE3EEK....",
        "....KEEEEEEeEE2E33EK....",
        "....KEEEEEEEEEE3EEEK....",
        ".....KEEEEEEEEEEEEK.....",
        ".....KEEEEEeEEEEEEK.....",
        "......KEEEEEEEEEEK......",
        ".......KKEEEEEEKK.......",
        ".........KKKKKK.........",
        "........................",
        "........................",
        "........................",
    )

    val CRIA: List<String> = listOf(
        "........................",
        "........................",
        "........................",
        "........................",
        ".............H...H......",
        "............KHK.KHK.....",
        "...........KBBBKBBBK....",
        "..........KBBBBBBBBBK...",
        "..........KBBBBTTBBBBK..",
        "..........KBGBBQWBBBBK..",
        "..........KBGBBRRBBBBBK.",
        "...........KBBBdBBMMMMK.",
        ".......ww..KBBBBBBBBBK..",
        "......wxxw.KBBBBBBBKK...",
        "......wxxwKKBBVVBBBK....",
        ".......wwBBBBVVVVBBK....",
        "........KBBBBVVVVVBBK...",
        "........KBBBBVVVVVBBK...",
        "..KK....KBBBBVVVVBBBK...",
        ".KBBK...KBBBBBVVBBBBK...",
        ".KBBBK.KBBBBBBBBBBBBK...",
        "..KBBBKBBBKKBBBKKBBBK...",
        "...KKKKKKK..KKK..KKK....",
        "........................",
    )

    val JOVEN: List<String> = listOf(
        "........................",
        "................H...H...",
        "...............HK..HK...",
        "..w...........KBBKKBBK..",
        "..ww.........KBBBBBBBBK.",
        "..wxw.......KBBBBTTBBBBK",
        "..wxxw......KBGBBQWBBBBK",
        "..wxxxw.....KBGBBRRBBBBK",
        "..wxxxxw.....KBBBdBMMMMK",
        "..wxxxxxw.....KBBBBBBBK.",
        "...wxxxxxwK..KBBBBBKKK..",
        "....wwwwwwBKKBBVVBBK....",
        ".........KBBBBBVVVBBK...",
        "........KBBBBBVVVVBBK...",
        ".......KBBBBBBVVVVBBK...",
        "......KBBBBBBBVVVBBBK...",
        ".KK...KBBBBBBBBVVBBBK...",
        "KBBK..KBBBBBBBBBBBBK....",
        "KBBBK.KBBBKKKKBBBBBK....",
        ".KBBBKBBBK...KBBBBK.....",
        "..KBBBBBK....KBHBHK.....",
        "...KKKKK.....KKKKKK.....",
        "........................",
        "........................",
    )

    val ADULTO: List<String> = listOf(
        "...w............H...H...",
        "...ww..........HK..HK...",
        "...wxw........KAAKKAAK..",
        "...wxxw.......KBBBBBBBK.",
        "...wxaxw.....KBBBBTTBBBK",
        "...wxxaxw....KBGBBQWBBBK",
        "...wxxxaxw...KBGBBRRBBBK",
        "...wxxxxaxw...KBBBdaMMMK",
        "...wxxxxxaxw...KBaBBBBK.",
        "...wxxxxxxaxw.KBBBaKKK..",
        "....wxxxxxxxwKBBBAVK....",
        ".....wwwwwwwBBBBAVVBK...",
        "...........KBBBAVVVBK...",
        "..........KBBaBAVVVVBK..",
        ".........KBBaBBAVVVVBK..",
        "........KBBaBBBAVVVBBK..",
        ".KK.....KBBBBBBBAVVBBK..",
        "KBBK....KBBBBBBBBBBBBK..",
        "KBaBK...KBBBKKKKKBBBBK..",
        ".KBBaK.KBBBK....KBBBBK..",
        "..KBBBBBBBK.....KBHBHBK.",
        "...KKKKKKK......KKKKKKK.",
        "........................",
        "........................",
    )

    fun de(etapa: Etapa): List<String> = when (etapa) {
        Etapa.HUEVO -> HUEVO
        Etapa.CRIA -> CRIA
        Etapa.JOVEN -> JOVEN
        Etapa.ADULTO -> ADULTO
    }

    /** El color de un píxel en un modo; null si va vacío. [grietas] (0–3) cuántas grietas se ven en el huevo. */
    fun color(c: Char, modo: Modo, grietas: Int): Color? {
        val cuerpo = PALETA.getValue('B')
        val huevo = PALETA.getValue('E')
        return when (c) {
            '.' -> null
            'T', 'Q' -> if (modo == Modo.TRISTE || modo == Modo.PARPADEO) cuerpo else PALETA.getValue('R')
            'W' -> if (modo == Modo.TRISTE || modo == Modo.PARPADEO) cuerpo else PALETA.getValue('W')
            'R' -> if (modo == Modo.PARPADEO) cuerpo else PALETA.getValue('R')
            'M' -> if (modo == Modo.COME) PALETA.getValue('x') else cuerpo
            'd' -> if (modo == Modo.TRISTE) PALETA.getValue('L') else cuerpo
            '1' -> if (grietas >= 1) PALETA.getValue('R') else huevo
            '2' -> if (grietas >= 2) PALETA.getValue('R') else huevo
            '3' -> if (grietas >= 3) PALETA.getValue('R') else huevo
            else -> PALETA[c]
        }
    }

    enum class Modo { NORMAL, PARPADEO, COME, TRISTE }

    /** Una moneda de 4×4 que cae en la boca cuando come. */
    val MONEDA: List<String> = listOf(".OO.", "OWOO", "OOOO", ".OO.")
}
