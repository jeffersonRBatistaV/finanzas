package com.jeffersonbatista.finanzas.ui

import com.jeffersonbatista.finanzas.dominio.Etapa
import com.jeffersonbatista.finanzas.ui.mascota.Hueso
import com.jeffersonbatista.finanzas.ui.mascota.Modelo3D
import com.jeffersonbatista.finanzas.ui.mascota.Pose3D
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Modelo3DTest {
    private fun leer(e: Etapa) = Modelo3D.leer(File("src/main/assets/mascota/${e.name.lowercase()}.drg").readBytes())

    @Test fun losCuatroModelosSeLeenYSusIndicesExisten() = Etapa.entries.forEach { e ->
        val m = leer(e)
        val vertices = m.vertices.capacity() / Modelo3D.BYTES_VERTICE
        val i = m.indices.asShortBuffer()
        assertEquals(0, m.totalIndices % 3)
        while (i.hasRemaining()) assertTrue(e.name, (i.get().toInt() and 0xFFFF) < vertices)
        // Cada hueso va después de su padre: así se arma en una sola pasada
        m.padres.forEachIndexed { h, p -> assertTrue(p < h) }
        for (v in 0 until vertices) for (k in 22..23) assertTrue(m.vertices.get(v * Modelo3D.BYTES_VERTICE + k) in 0 until Hueso.TOTAL)
    }

    @Test fun lasPosesSiempreDanNumerosFinitos() = Etapa.entries.forEach { e ->
        val pose = Pose3D(leer(e), e)
        for (paso in 0..200) {
            val t = paso * 0.1f
            pose.calcular(t, (paso % 11) / 10f, if (paso % 2 == 0) t % 1f else -1f, (paso % 5) / 4f, paso % 4, true)
            assertTrue(pose.huesos.all { it.isFinite() && kotlin.math.abs(it) < 20f })
            assertTrue(pose.parpado in 0f..1f)
        }
    }

    @Test fun laMonedaSoloSeVeAlComer() {
        val pose = Pose3D(leer(Etapa.CRIA), Etapa.CRIA)
        pose.calcular(1f, 0f, -1f, 0f, 0, true)
        assertEquals(0f, pose.huesos[Hueso.MONEDA * 16], 0f)
        pose.calcular(1f, 0f, 0f, 0f, 0, true)
        assertTrue(pose.huesos[Hueso.MONEDA * 16] > 0.5f)
    }
}
