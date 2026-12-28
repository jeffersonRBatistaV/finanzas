package com.jeffersonbatista.finanzas.ui.mascota

import com.jeffersonbatista.finanzas.dominio.Etapa
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** Matrices de 4×4 por columnas, como las quiere OpenGL. */
internal object Mat {
    fun mul(a: FloatArray, b: FloatArray): FloatArray {
        val o = FloatArray(16)
        for (i in 0..3) for (j in 0..3) {
            var s = 0f
            for (k in 0..3) s += a[k * 4 + j] * b[i * 4 + k]
            o[i * 4 + j] = s
        }
        return o
    }

    fun mover(x: Float, y: Float, z: Float) = floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, x, y, z, 1f)
    fun escalar(x: Float, y: Float, z: Float) = floatArrayOf(x, 0f, 0f, 0f, 0f, y, 0f, 0f, 0f, 0f, z, 0f, 0f, 0f, 0f, 1f)
    fun girarX(a: Float) = floatArrayOf(1f, 0f, 0f, 0f, 0f, cos(a), sin(a), 0f, 0f, -sin(a), cos(a), 0f, 0f, 0f, 0f, 1f)
    fun girarY(a: Float) = floatArrayOf(cos(a), 0f, -sin(a), 0f, 0f, 1f, 0f, 0f, sin(a), 0f, cos(a), 0f, 0f, 0f, 0f, 1f)
    fun girarZ(a: Float) = floatArrayOf(cos(a), sin(a), 0f, 0f, -sin(a), cos(a), 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)

    fun perspectiva(grados: Float, aspecto: Float, cerca: Float, lejos: Float): FloatArray {
        val f = (1 / kotlin.math.tan(grados * PI / 360)).toFloat()
        return floatArrayOf(
            f / aspecto, 0f, 0f, 0f, 0f, f, 0f, 0f,
            0f, 0f, (lejos + cerca) / (cerca - lejos), -1f, 0f, 0f, 2 * lejos * cerca / (cerca - lejos), 0f,
        )
    }
}

/** Cómo se mueve el dragón: calcula los huesos y los ojos para un instante. No guarda nada entre cuadros. */
class Pose3D(private val modelo: Modelo3D, private val etapa: Etapa) {
    /** Las matrices de los huesos, seguidas, para uHuesos. */
    val huesos = FloatArray(Hueso.TOTAL * 16)
    var parpado = 0f; private set
    var fiereza = 0f; private set
    var lagrima = false; private set

    private val giro = Array(Hueso.TOTAL) { FloatArray(3) }
    private val mueve = Array(Hueso.TOTAL) { FloatArray(3) }
    private val escala = Array(Hueso.TOTAL) { FloatArray(3) }
    private val mundo = arrayOfNulls<FloatArray>(Hueso.TOTAL)

    /**
     * [t] segundos; [tristeza] 0–1; [bocado] 0–1 dentro de un bocado o negativo si no come;
     * [aleteo] 0–1; [grietas] 0–3; [parpadea] false para no congelar un parpadeo al detenerse.
     */
    fun calcular(t: Float, tristeza: Float, bocado: Float, aleteo: Float, grietas: Int, parpadea: Boolean) {
        for (i in 0 until Hueso.TOTAL) {
            giro[i].fill(0f); mueve[i].fill(0f); escala[i].fill(1f)
        }
        escala[Hueso.MONEDA].fill(0f)
        parpado = 0f
        lagrima = false
        if (etapa == Etapa.HUEVO) huevo(t, grietas) else dragon(t, tristeza, bocado, aleteo, parpadea)
        armar()
    }

    private fun huevo(t: Float, grietas: Int) {
        // De vez en cuando algo empuja desde adentro; más fuerte mientras más grietas
        val empuje = if (grietas >= 2) max(0f, sin(t * 1.1f)).pow(6) * (grietas - 1) * 0.06f else 0f
        giro[Hueso.CUERPO][2] = sin(t * 17f) * empuje + sin(t * 1.3f) * 0.012f
    }

    private fun dragon(t: Float, tr: Float, bocado: Float, aleteo: Float, parpadea: Boolean) {
        val aire = sin(t * 1.9f)
        escala[Hueso.CUERPO][0] = 1 + 0.008f * aire
        escala[Hueso.CUERPO][1] = 1 + 0.012f * aire
        escala[Hueso.CUERPO][2] = 1 + 0.016f * aire
        giro[Hueso.CUELLO][0] = 0.03f * aire + tr * 0.38f
        giro[Hueso.CUELLO][1] = 0.08f * sin(t * 0.53f)
        giro[Hueso.CABEZA][0] = -0.03f * aire + tr * 0.18f
        giro[Hueso.CABEZA][1] = 0.20f * sin(t * 0.53f + 0.5f) * (1 - tr * 0.6f)
        giro[Hueso.CABEZA][2] = 0.05f * sin(t * 0.8f)

        val reposo = 0.05f * sin(t * 1.9f - 0.6f) - tr * 0.45f
        val golpe = aleteo * sin(t * 9f)
        val ala = reposo + golpe * 0.45f
        val punta = reposo * 0.6f + aleteo * sin(t * 9f - 0.9f) * 0.4f
        val atras = -0.10f * tr - 0.125f * aleteo
        giro[Hueso.ALA_I][1] = atras; giro[Hueso.ALA_I][2] = ala; giro[Hueso.ALA_I2][2] = punta
        giro[Hueso.ALA_D][1] = -atras; giro[Hueso.ALA_D][2] = -ala; giro[Hueso.ALA_D2][2] = -punta
        for (i in 0..2) giro[Hueso.COLA_1 + i][1] = (0.05f + 0.05f * i) * sin(t * 1.4f - i * 0.8f) * (1 - tr * 0.7f)

        if (bocado >= 0f) comer(bocado)

        // Un parpadeo rápido cada 3.7 segundos
        val ciclo = t % 3.7f
        val cierra = if (parpadea && ciclo < 0.22f) sin(ciclo / 0.22f * PI.toFloat()) else 0f
        parpado = max(tr * 0.3f, cierra)
        val base = when (etapa) { Etapa.CRIA -> 0.25f; Etapa.JOVEN -> 0.7f; else -> 1f }
        fiereza = base * (1 - tr) - tr
        lagrima = tr > 0.8f
    }

    /** La moneda cae de frente a la boca, se la traga y mastica. */
    private fun comer(k: Float) {
        val abre = if (k < 0.55f) min(1f, k / 0.25f) else max(0f, 1 - (k - 0.55f) / 0.12f)
        val mastica = if (k > 0.67f) abs(sin((k - 0.67f) / 0.33f * 2 * PI.toFloat())) * 0.35f else 0f
        giro[Hueso.MANDIBULA][0] = (abre + mastica) * 0.55f
        giro[Hueso.CABEZA][0] -= abre * 0.28f
        if (k < 0.55f) {
            val falta = 1 - min(1f, k / 0.5f)
            val tam = (if (k < 0.45f) 1f else max(0f, 1 - (k - 0.45f) / 0.1f)) * (if (etapa == Etapa.CRIA) 0.8f else 1f)
            escala[Hueso.MONEDA].fill(tam)
            mueve[Hueso.MONEDA][1] = falta * 0.33f * modelo.alto
            mueve[Hueso.MONEDA][2] = 0.10f + falta * 0.20f * modelo.alto
            giro[Hueso.MONEDA][0] = k * 9f
        }
    }

    private fun armar() {
        val p = modelo.pivotes
        for (i in 0 until Hueso.TOTAL) {
            val (x, y, z) = Triple(p[i * 3], p[i * 3 + 1], p[i * 3 + 2])
            val g = giro[i]
            var m = Mat.mul(
                Mat.mover(x + mueve[i][0], y + mueve[i][1], z + mueve[i][2]),
                Mat.mul(Mat.girarY(g[1]), Mat.mul(Mat.girarX(g[0]), Mat.mul(Mat.girarZ(g[2]), Mat.escalar(escala[i][0], escala[i][1], escala[i][2])))),
            )
            // La moneda está modelada en el origen; lo demás, en su sitio
            if (i != Hueso.MONEDA) m = Mat.mul(m, Mat.mover(-x, -y, -z))
            val padre = modelo.padres[i]
            val w = if (padre < 0) m else Mat.mul(mundo[padre]!!, m)
            mundo[i] = w
            w.copyInto(huesos, i * 16)
        }
    }
}
