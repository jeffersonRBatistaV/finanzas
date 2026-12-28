package com.jeffersonbatista.finanzas.ui.mascota

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Huesos del modelo, en el orden de arte/mascota/generar.py. */
object Hueso {
    const val RAIZ = 0
    const val CUERPO = 1
    const val CUELLO = 2
    const val CABEZA = 3
    const val MANDIBULA = 4
    const val ALA_I = 5
    const val ALA_I2 = 6
    const val ALA_D = 7
    const val ALA_D2 = 8
    const val COLA_1 = 9
    const val COLA_3 = 11
    const val MONEDA = 12
    const val LAGRIMA = 13
    const val TOTAL = 14
}

/** Un modelo .drg leído: los vértices e índices van tal cual a la tarjeta gráfica. */
class Modelo3D(
    val alto: Float,
    val padres: IntArray,
    /** x, y, z de cada hueso. */
    val pivotes: FloatArray,
    val vertices: ByteBuffer,
    val indices: ByteBuffer,
    val totalIndices: Int,
) {
    companion object {
        const val BYTES_VERTICE = 28
        private const val MAGIA = 0x31475244 // "DRG1"

        fun leer(datos: ByteArray): Modelo3D {
            val b = ByteBuffer.wrap(datos).order(ByteOrder.LITTLE_ENDIAN)
            require(b.int == MAGIA) { "No es un modelo .drg" }
            val huesos = b.short.toInt() and 0xFFFF
            require(huesos == Hueso.TOTAL) { "Huesos: $huesos" }
            val nv = b.short.toInt() and 0xFFFF
            val ni = b.int
            val alto = b.float
            b.float // radio, solo informativo
            val padres = IntArray(huesos)
            val pivotes = FloatArray(huesos * 3)
            for (i in 0 until huesos) {
                padres[i] = b.short.toInt()
                b.short
                for (k in 0..2) pivotes[i * 3 + k] = b.float
            }
            fun tramo(bytes: Int): ByteBuffer {
                val d = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder())
                d.put(datos, b.position(), bytes)
                d.position(0)
                b.position(b.position() + bytes)
                return d
            }
            val vertices = tramo(nv * BYTES_VERTICE)
            val indices = tramo(ni * 2)
            require(!b.hasRemaining()) { "Sobran ${b.remaining()} bytes" }
            return Modelo3D(alto, padres, pivotes, vertices, indices, ni)
        }
    }
}
