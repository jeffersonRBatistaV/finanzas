package com.jeffersonbatista.finanzas.dominio

/** Qué hacer para que la mascota coma y crezca, con las cifras de hoy. */
data class GuiaMascota(
    /** Lo de hoy, con la cifra. */
    val hoy: String,
    /** Lo mismo sin cifras, para la tarjeta del Panel: el monto ya está justo debajo. */
    val breve: String,
    /** Lo que gana (o pierde) mañana según cómo va el día: "+7 🍖 y +10 XP". Null si no se puede calcular. */
    val efectoHoy: String?,
    val vaBien: Boolean,
    /** Qué falta del ahorro de la quincena; null si no hay ahorro que cumplir. */
    val ahorro: String?,
    val ahorroHecho: Boolean,
    /** Días seguidos dentro del límite y cuántos faltan para el próximo bono. */
    val racha: Int,
    val faltanRacha: Int,
    val nivelSiguiente: Int,
    val faltaXp: Int,
    /** Maneras de llegar al próximo nivel, de la más constante a la más rápida. */
    val caminos: List<String>,
    /** La próxima etapa, el nivel en que llega y la XP que falta; null si ya es adulto. */
    val etapaSiguiente: Etapa?,
    val nivelEtapa: Int,
    val faltaXpEtapa: Int,
)

enum class TipoCelebracion { ECLOSION, EVOLUCION, AHORRO }

/** Un momento que merece pantalla completa. */
data class Celebracion(val tipo: TipoCelebracion, val antes: Etapa, val ahora: Etapa, val conAhorro: Boolean)

object Guia {
    fun de(m: EstadoMascota, l: EstadoLimite, compromisos: List<Compromiso>): GuiaMascota {
        val a = compromisos.firstOrNull { it.tipo == TipoCompromiso.AHORRO }
        val completaRacha = (m.racha + 1) % Mascota.DIAS_RACHA == 0
        val vaBien = l.activo && !l.pasado
        val huevo = m.etapa == Etapa.HUEVO
        val premio = if (huevo) "mañana el huevo avanza" else "mañana come"
        val hoy = when {
            !l.activo -> "Pon tus cobros en Ajustes para que pueda ${if (huevo) "eclosionar" else "comer"}."
            l.pasado -> "Hoy te pasaste por ${pesosEnteros(-l.quedaHoy)}: mañana ${if (huevo) "el huevo se enfría" else "tendrá más hambre"}."
            l.quedaHoy < 100L -> "No gastes más hoy y $premio."
            else -> "Gasta ${pesosEnteros(l.quedaHoy)} o menos hoy y $premio."
        }
        val cambio = if (vaBien) Mascota.COMIDA_DIA - Mascota.DECAE else -Mascota.DECAE - Mascota.CASTIGO_DIA
        val comida = (m.hambre + cambio).coerceIn(0, 100) - m.hambre
        val xp = if (vaBien) Mascota.XP_DIA + (if (completaRacha) Mascota.XP_RACHA else 0) else 0
        val efecto = listOfNotNull(
            comida.takeIf { it != 0 }?.let { if (it > 0) "+$it 🍖" else "$it 🍖" },
            xp.takeIf { it > 0 }?.let { "+$it XP" },
        ).joinToString(" y ")
        val falta = m.xpDelNivel - m.xpEnNivel
        val etapa = Etapa.entries.getOrNull(m.etapa.ordinal + 1)
        val nivelEtapa = etapa?.let { Mascota.nivelDe(it) } ?: m.nivel
        return GuiaMascota(
            hoy = hoy,
            breve = when {
                !l.activo -> hoy
                l.pasado -> if (huevo) "Hoy te pasaste: mañana el huevo se enfría." else "Hoy te pasaste: mañana tendrá más hambre."
                else -> if (huevo) "Si hoy no te pasas, el huevo avanza." else "Si hoy no te pasas, mañana come."
            },
            efectoHoy = efecto.takeIf { l.activo && it.isNotEmpty() },
            vaBien = vaBien,
            ahorro = a?.let {
                if (it.hecho) "Ahorro de la quincena cumplido."
                else "Mueve ${pesosEnteros(it.falta)} a tu ahorro antes del próximo cobro: se llena y gana ${Mascota.XP_AHORRO} XP."
            },
            ahorroHecho = a?.hecho == true,
            racha = m.racha,
            faltanRacha = Mascota.DIAS_RACHA - m.racha % Mascota.DIAS_RACHA,
            nivelSiguiente = m.nivel + 1,
            faltaXp = falta,
            // Si hoy ya se pasó, la racha arranca de cero mañana
            caminos = caminos(falta, if (l.pasado) 0 else m.racha, a, l.pasado),
            etapaSiguiente = etapa,
            nivelEtapa = nivelEtapa,
            faltaXpEtapa = if (etapa == null) 0 else Mascota.xpPara(nivelEtapa) - m.xp,
        )
    }

    private fun caminos(falta: Int, racha: Int, ahorro: Compromiso?, pasado: Boolean): List<String> {
        val resto = falta - Mascota.XP_AHORRO
        return listOfNotNull(
            when (val n = diasPara(falta, racha)) {
                1 -> if (pasado) "Cierra mañana dentro del límite" else "Cierra hoy dentro del límite"
                else -> "Cierra $n días seguidos dentro del límite"
            },
            when {
                ahorro == null || ahorro.hecho -> null
                resto <= 0 -> "O cumple el ahorro de la quincena: con eso basta"
                else -> "O cumple el ahorro de la quincena y cierra ${dias(diasPara(resto, racha))} dentro del límite"
            },
        )
    }

    /** Días seguidos dentro del límite para ganar [xp], contando los bonos de racha. */
    fun diasPara(xp: Int, racha: Int): Int {
        var ganada = 0
        var n = 0
        while (ganada < xp) {
            n++
            ganada += Mascota.XP_DIA
            if ((racha + n) % Mascota.DIAS_RACHA == 0) ganada += Mascota.XP_RACHA
        }
        return n
    }

    fun dias(n: Int) = if (n == 1) "1 día" else "$n días"

    /** El último ahorro cumplido, como texto para recordar que ya se celebró. */
    fun ultimoAhorro(m: EstadoMascota): String = m.eventos.lastOrNull { it.tipo == TipoEvento.AHORRO }?.fecha?.toString().orEmpty()

    /** Lo que toca celebrar, según la última etapa y el último ahorro que ya viste. */
    fun celebracion(m: EstadoMascota, etapaVista: Etapa, ahorroVisto: String): Celebracion? {
        val ahorro = ultimoAhorro(m) > ahorroVisto
        val tipo = when {
            m.etapa <= etapaVista -> if (ahorro) TipoCelebracion.AHORRO else return null
            etapaVista == Etapa.HUEVO -> TipoCelebracion.ECLOSION
            else -> TipoCelebracion.EVOLUCION
        }
        return Celebracion(tipo, etapaVista, m.etapa, ahorro)
    }
}
