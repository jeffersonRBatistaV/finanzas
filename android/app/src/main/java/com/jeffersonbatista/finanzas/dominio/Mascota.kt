package com.jeffersonbatista.finanzas.dominio

import java.time.LocalDate
import kotlin.math.floor
import kotlin.math.sqrt

enum class Etapa(val titulo: String) { HUEVO("Huevo"), CRIA("Cría"), JOVEN("Joven"), ADULTO("Adulto") }

enum class Animo { FELIZ, BIEN, HAMBRIENTO, TRISTE }

enum class TipoEvento { DIA_BIEN, DIA_MAL, RACHA, AHORRO, SIN_AHORRO, NIVEL }

/** Algo que le pasó a la mascota: comió, pasó hambre o creció. */
data class EventoMascota(
    val fecha: LocalDate,
    val tipo: TipoEvento,
    val hambre: Int,
    val xp: Int,
    val texto: String,
)

data class EstadoMascota(
    val nombre: String,
    val nacio: LocalDate,
    /** 0 = muerta de hambre, 100 = llena. Nunca muere. */
    val hambre: Int,
    /** Nunca baja. */
    val xp: Int,
    /** En orden: el último es el más reciente. */
    val eventos: List<EventoMascota>,
) {
    val nivel: Int get() = Mascota.nivel(xp)
    val etapa: Etapa get() = Mascota.etapa(nivel)
    val animo: Animo get() = Mascota.animo(hambre)

    /** XP ganada dentro del nivel actual y la que hace falta para el siguiente. */
    val xpEnNivel: Int get() = xp - Mascota.xpPara(nivel)
    val xpDelNivel: Int get() = Mascota.xpPara(nivel + 1) - Mascota.xpPara(nivel)

    /** Días seguidos cerrados dentro del límite, contando desde el último. */
    val racha: Int get() = eventos.asReversed().asSequence()
        .takeWhile { it.tipo != TipoEvento.DIA_MAL }.count { it.tipo == TipoEvento.DIA_BIEN }

    /** Lo que dice cuando no hay nada nuevo que contar. */
    val frase: String get() {
        val quien = nombre.ifBlank { "Tu dragón" }
        return when {
            etapa == Etapa.HUEVO -> when (animo) {
                Animo.FELIZ, Animo.BIEN -> "El huevo está tibio. Cierra días dentro del límite para que eclosione."
                else -> "El huevo se está enfriando. Ahorra y no te pases para que eclosione."
            }
            animo == Animo.FELIZ -> "$quien está lleno y contento. Sigue así."
            animo == Animo.BIEN -> "$quien está bien. Un día dentro del límite le da de comer."
            animo == Animo.HAMBRIENTO -> "$quien tiene hambre. Hoy no te pases del límite."
            else -> "$quien está débil y triste. Cumple el ahorro para llenarlo otra vez."
        }
    }
}

/**
 * Una mascota que come cuando ahorras y no te pasas. Su estado no se guarda: se recalcula desde
 * que nació con los mismos datos del límite y del ahorro, así nunca se descuadra.
 */
object Mascota {
    const val CLAVE_NACIO = "mascota:nacio"
    const val CLAVE_NOMBRE = "mascota:nombre"

    const val HAMBRE_INICIAL = 70
    /** Lo que baja cada día terminado, pase lo que pase. */
    const val DECAE = 8
    /** Lo que come un día dentro del límite (neto: +7). */
    const val COMIDA_DIA = 15
    /** Lo que baja de más un día en que te pasaste (neto: −18). */
    const val CASTIGO_DIA = 10
    const val XP_DIA = 10
    const val DIAS_RACHA = 7
    const val XP_RACHA = 30
    const val XP_AHORRO = 100
    const val CASTIGO_SIN_AHORRO = 25
    private const val XP_BASE = 25

    fun nivel(xp: Int): Int = floor(sqrt(xp.toDouble() / XP_BASE)).toInt() + 1

    /** XP total que hace falta para llegar al nivel [n]. */
    fun xpPara(n: Int): Int = XP_BASE * (n - 1) * (n - 1)

    fun etapa(nivel: Int): Etapa = Etapa.entries.last { nivel >= nivelDe(it) }

    /** El nivel en que llega cada etapa. */
    fun nivelDe(etapa: Etapa): Int = when (etapa) {
        Etapa.HUEVO -> 0
        Etapa.CRIA -> 2
        Etapa.JOVEN -> 5
        Etapa.ADULTO -> 10
    }

    fun animo(hambre: Int): Animo = when {
        hambre >= 70 -> Animo.FELIZ
        hambre >= 40 -> Animo.BIEN
        hambre >= 15 -> Animo.HAMBRIENTO
        else -> Animo.TRISTE
    }

    fun nacimiento(config: Map<String, String>): LocalDate? =
        config[CLAVE_NACIO]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /** Lo que le pasó, antes de aplicarlo. En un mismo día, primero el día y luego el ahorro. */
    private data class Suceso(val fecha: LocalDate, val orden: Int, val tipo: TipoEvento)

    fun calcular(f: Foto, nacio: LocalDate, hoy: LocalDate, nombre: String = ""): EstadoMascota {
        val sucesos = mutableListOf<Suceso>()
        val actual = Quincena.de(hoy)
        var q = Quincena.de(nacio)
        while (!q.inicio.isAfter(actual.inicio)) {
            val l = f.limite(hoy, q)
            if (l.activo) {
                l.cierres.filterKeys { !it.isBefore(nacio) && it.isBefore(hoy) }.forEach { (dia, bien) ->
                    sucesos += Suceso(dia, 0, if (bien) TipoEvento.DIA_BIEN else TipoEvento.DIA_MAL)
                }
            }
            ahorro(f, q, nacio, hoy)?.let { sucesos += it }
            q = q.siguiente()
        }
        return aplicar(sucesos.sortedWith(compareBy({ it.fecha }, { it.orden })), nacio, nombre)
    }

    /** Si el ahorro de la quincena se cumplió (después de nacer) o si la quincena cerró sin él. */
    private fun ahorro(f: Foto, q: Quincena, nacio: LocalDate, hoy: LocalDate): Suceso? {
        val terminada = hoy.isAfter(q.fin)
        val c = f.compromisos(if (terminada) q.fin else hoy, q).firstOrNull { it.tipo == TipoCompromiso.AHORRO } ?: return null
        if (c.hecho) {
            val fecha = f.aportes
                .filter { !it.borrado && !it.id.startsWith("cierre-") }
                .map { LocalDate.parse(it.fecha) }
                .filter { q.contiene(it) }
                .maxOrNull() ?: return null
            if (fecha.isBefore(nacio) || fecha.isAfter(hoy)) return null
            return Suceso(fecha, 1, TipoEvento.AHORRO)
        }
        if (!terminada || q.fin.isBefore(nacio)) return null
        return Suceso(q.fin.plusDays(1), 1, TipoEvento.SIN_AHORRO)
    }

    private fun aplicar(sucesos: List<Suceso>, nacio: LocalDate, nombre: String): EstadoMascota {
        var hambre = HAMBRE_INICIAL
        var xp = 0
        var racha = 0
        val eventos = mutableListOf<EventoMascota>()
        fun pasa(fecha: LocalDate, tipo: TipoEvento, nuevaHambre: Int, ganada: Int, texto: String) {
            val antes = hambre
            hambre = nuevaHambre.coerceIn(0, 100)
            val nivelAntes = nivel(xp)
            xp += ganada
            eventos += EventoMascota(fecha, tipo, hambre - antes, ganada, texto)
            val n = nivel(xp)
            if (n > nivelAntes) {
                val texto2 = when {
                    etapa(nivelAntes) == Etapa.HUEVO -> "¡El huevo eclosionó! Nivel $n"
                    etapa(n) != etapa(nivelAntes) -> "¡Evolucionó a ${etapa(n).titulo.lowercase()}! Nivel $n"
                    else -> "¡Subió a nivel $n!"
                }
                eventos += EventoMascota(fecha, TipoEvento.NIVEL, 0, 0, texto2)
            }
        }
        for (s in sucesos) {
            val dia = fechaCorta(s.fecha)
            when (s.tipo) {
                TipoEvento.DIA_BIEN -> {
                    pasa(s.fecha, s.tipo, hambre - DECAE + COMIDA_DIA, XP_DIA, "El $dia cerraste dentro del límite")
                    racha++
                    if (racha % DIAS_RACHA == 0) pasa(s.fecha, TipoEvento.RACHA, hambre, XP_RACHA, "¡$racha días seguidos dentro del límite!")
                }
                TipoEvento.DIA_MAL -> {
                    racha = 0
                    pasa(s.fecha, s.tipo, hambre - DECAE - CASTIGO_DIA, 0, "El $dia te pasaste del límite")
                }
                TipoEvento.AHORRO -> pasa(s.fecha, s.tipo, 100, XP_AHORRO, "Cumpliste el ahorro de la quincena: comida grande")
                TipoEvento.SIN_AHORRO -> pasa(s.fecha, s.tipo, hambre - CASTIGO_SIN_AHORRO, 0, "La quincena cerró sin el ahorro")
                else -> {}
            }
        }
        return EstadoMascota(nombre, nacio, hambre, xp, eventos)
    }

    private val MESES = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")
    private fun fechaCorta(d: LocalDate) = "${d.dayOfMonth} ${MESES[d.monthValue - 1]}"
}
