package com.jeffersonbatista.finanzas.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.IOException
import java.net.UnknownHostException

class MotivoTest {
    private class Claro(m: String) : IOException(m), ErrorClaro

    @Test
    fun `sin internet no muestra el texto del sistema`() {
        val m = motivo(UnknownHostException("Unable to resolve host \"ejemplo.com\""))
        assertFalse(m.contains("resolve"))
        assertFalse(motivo(IllegalStateException("null pointer")).contains("null"))
    }

    @Test
    fun `lo que ya está escrito para la persona se respeta`() {
        assertEquals("El token no es válido.", motivo(Claro("El token no es válido")))
        assertEquals("Llegaste al tope de hoy.", motivo(Claro("Llegaste al tope de hoy.")))
    }
}
