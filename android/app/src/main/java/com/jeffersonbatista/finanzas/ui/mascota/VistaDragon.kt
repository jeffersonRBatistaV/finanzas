package com.jeffersonbatista.finanzas.ui.mascota

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Choreographer
import android.view.TextureView
import android.view.View
import com.jeffersonbatista.finanzas.dominio.Etapa
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/** Lo que se quiere ver; el dibujante llega ahí con suavidad. */
data class Escena(
    val etapa: Etapa,
    val tristeza: Float = 0f,
    val contento: Boolean = false,
    val comiendo: Boolean = false,
    val fiesta: Boolean = false,
    val grietas: Int = 0,
    /** Grados que lo giró el dedo. */
    val giro: Float = 0f,
    /** De cerca, para la tarjeta pequeña. */
    val retrato: Boolean = false,
    /** Siempre en movimiento; si no, se mueve un rato y se queda quieto para no gastar batería. */
    val siempre: Boolean = false,
)

/** Hacia dónde mira la cámara (altura) y cuánto abarca alrededor. */
private fun encuadre(e: Escena): Pair<Float, Float> = when (e.etapa) {
    Etapa.HUEVO -> 0.64f to 0.84f
    Etapa.CRIA -> if (e.retrato) 0.72f to 0.88f else 0.72f to 0.90f
    Etapa.JOVEN -> if (e.retrato) 1.28f to 0.66f else 0.95f to 1.22f
    Etapa.ADULTO -> if (e.retrato) 1.76f to 0.80f else 1.22f to 1.72f
}

/**
 * Dibuja el dragón con OpenGL ES 2 en su propio hilo y con fondo transparente.
 * Si el teléfono no puede, avisa por [alFallar] una sola vez.
 */
@SuppressLint("ViewConstructor")
class VistaDragon(context: Context, private val alFallar: () -> Unit) : TextureView(context), TextureView.SurfaceTextureListener {
    private var dibujante: Dibujante? = null
    private var visible = true

    var escena: Escena = Escena(Etapa.HUEVO)
        set(v) {
            if (field == v) return
            field = v
            dibujante?.mostrar(v)
        }

    init {
        isOpaque = false
        surfaceTextureListener = this
    }

    override fun onSurfaceTextureAvailable(s: SurfaceTexture, ancho: Int, alto: Int) {
        dibujante = Dibujante(context.applicationContext, s, ancho, alto, escena) { post(alFallar) }.also { it.visible(visible) }
    }

    override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, ancho: Int, alto: Int) {
        dibujante?.medir(ancho, alto)
    }

    /** El hilo del dibujante suelta la superficie cuando termina de usarla. */
    override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean {
        val d = dibujante ?: return true
        dibujante = null
        d.terminar()
        return false
    }

    override fun onSurfaceTextureUpdated(s: SurfaceTexture) {}

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        visible = visibility == View.VISIBLE
        dibujante?.visible(visible)
    }
}

private object Modelos {
    private val leidos = ConcurrentHashMap<Etapa, Modelo3D>()
    fun de(c: Context, e: Etapa): Modelo3D = leidos.getOrPut(e) {
        Modelo3D.leer(c.assets.open("mascota/${e.name.lowercase()}.drg").use { it.readBytes() })
    }
}

private class Dibujante(
    private val context: Context,
    private val superficie: SurfaceTexture,
    private var ancho: Int,
    private var alto: Int,
    private var escena: Escena,
    private val alFallar: () -> Unit,
) : Choreographer.FrameCallback {
    private val hilo = HandlerThread("dragon").apply { start() }
    private val cola = Handler(hilo.looper)

    // Todo lo de abajo se toca solo desde [hilo]
    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var contexto: EGLContext = EGL14.EGL_NO_CONTEXT
    private var ventana: EGLSurface = EGL14.EGL_NO_SURFACE
    private var programa = 0
    private val bufs = IntArray(2)
    private var cargada: Etapa? = null
    private lateinit var modelo: Modelo3D
    private lateinit var pose: Pose3D
    private var listo = false
    private var visible = true
    private var corriendo = false

    private var anterior = 0L
    private var t = 1f
    private var ritmo = 1f
    private var desdeCambio = 0f
    private var tristeza = escena.tristeza
    private var aleteo = 0f
    private var giro = escena.giro
    private var tComer = -1f

    init {
        cola.post { intentar { iniciar(); listo = true; seguir() } }
    }

    fun mostrar(e: Escena) = cola.post { escena = e; desdeCambio = 0f; seguir() }
    fun medir(w: Int, h: Int) = cola.post { ancho = w; alto = h; desdeCambio = 0f; seguir() }
    fun visible(v: Boolean) = cola.post { visible = v; if (v) { desdeCambio = 0f; seguir() } }
    fun terminar() {
        cola.post {
            corriendo = false
            listo = false
            Choreographer.getInstance().removeFrameCallback(this)
            soltar()
            superficie.release()
            hilo.quitSafely()
        }
    }

    private inline fun intentar(f: () -> Unit) {
        try {
            f()
        } catch (e: Exception) {
            Log.w("Dragon", "Sin 3D: ${e.message}")
            listo = false
            soltar()
            alFallar()
        }
    }

    private fun seguir() {
        if (corriendo || !listo || !visible) return
        corriendo = true
        anterior = 0L
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun doFrame(ns: Long) {
        if (!listo || !visible) { corriendo = false; return }
        // En la tarjeta bastan 30 cuadros por segundo
        if (!escena.siempre && anterior != 0L && ns - anterior < 30_000_000L) {
            Choreographer.getInstance().postFrameCallback(this)
            return
        }
        val dt = if (anterior == 0L) 0.016f else min(0.05f, (ns - anterior) / 1e9f)
        anterior = ns
        avanzar(dt)
        intentar { dibujar() }
        val quieto = ritmo < 0.02f && tComer < 0f && abs(tristeza - escena.tristeza) < 0.01f && abs(giro - escena.giro) < 0.1f
        if (listo && !quieto) Choreographer.getInstance().postFrameCallback(this) else corriendo = false
    }

    private fun avanzar(dt: Float) {
        desdeCambio += dt
        fun hacia(a: Float, b: Float, rapidez: Float) = a + (b - a) * min(1f, dt * rapidez)
        ritmo = hacia(ritmo, if (escena.siempre || escena.comiendo || escena.fiesta || desdeCambio < 12f) 1f else 0f, 2.5f)
        t += dt * ritmo
        tristeza = hacia(tristeza, escena.tristeza, 3f)
        giro = hacia(giro, escena.giro, 14f)
        // Contento: abre las alas y aletea un momento cada 8 segundos
        val saludo = if (escena.contento) max(0f, sin(min(1f, (t % 8f) / 1.6f) * PI.toFloat())) * 0.7f else 0f
        aleteo = hacia(aleteo, if (escena.fiesta) 1f else saludo * ritmo, 5f)
        // El último bocado se termina aunque ya no coma
        tComer = when {
            tComer < 0f -> if (escena.comiendo) 0f else -1f
            tComer + dt / BOCADO < 1f -> tComer + dt / BOCADO
            escena.comiendo -> 0f
            else -> -1f
        }
    }

    private fun iniciar() {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val v = IntArray(2)
        check(EGL14.eglInitialize(display, v, 0, v, 1)) { "eglInitialize" }
        val config = configurar(4) ?: configurar(0) ?: error("sin configuración EGL")
        contexto = EGL14.eglCreateContext(
            display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0,
        )
        check(contexto != EGL14.EGL_NO_CONTEXT) { "eglCreateContext" }
        ventana = EGL14.eglCreateWindowSurface(display, config, superficie, intArrayOf(EGL14.EGL_NONE), 0)
        check(ventana != EGL14.EGL_NO_SURFACE) { "eglCreateWindowSurface" }
        check(EGL14.eglMakeCurrent(display, ventana, ventana, contexto)) { "eglMakeCurrent" }

        fun leer(n: String) = context.assets.open("mascota/$n").use { it.readBytes().decodeToString() }
        programa = GLES20.glCreateProgram()
        for ((tipo, archivo) in listOf(GLES20.GL_VERTEX_SHADER to "dragon.vert", GLES20.GL_FRAGMENT_SHADER to "dragon.frag")) {
            val s = GLES20.glCreateShader(tipo)
            GLES20.glShaderSource(s, leer(archivo))
            GLES20.glCompileShader(s)
            GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, v, 0)
            check(v[0] != 0) { "$archivo: ${GLES20.glGetShaderInfoLog(s)}" }
            GLES20.glAttachShader(programa, s)
            GLES20.glDeleteShader(s)
        }
        GLES20.glLinkProgram(programa)
        GLES20.glGetProgramiv(programa, GLES20.GL_LINK_STATUS, v, 0)
        check(v[0] != 0) { GLES20.glGetProgramInfoLog(programa) }
        GLES20.glUseProgram(programa)
        GLES20.glGenBuffers(2, bufs, 0)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glClearColor(0f, 0f, 0f, 0f)
    }

    private fun configurar(muestras: Int): EGLConfig? {
        val pide = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_DEPTH_SIZE, 16,
            EGL14.EGL_SAMPLE_BUFFERS, if (muestras > 0) 1 else 0, EGL14.EGL_SAMPLES, muestras, EGL14.EGL_NONE,
        )
        val hay = arrayOfNulls<EGLConfig>(1)
        val n = IntArray(1)
        return if (EGL14.eglChooseConfig(display, pide, 0, hay, 0, 1, n, 0) && n[0] > 0) hay[0] else null
    }

    private fun cargar(e: Etapa) {
        modelo = Modelos.de(context, e)
        pose = Pose3D(modelo, e)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, bufs[0])
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, modelo.vertices.capacity(), modelo.vertices.duplicate(), GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, bufs[1])
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, modelo.indices.capacity(), modelo.indices.duplicate(), GLES20.GL_STATIC_DRAW)
        fun atributo(nombre: String, n: Int, tipo: Int, normaliza: Boolean, desde: Int) {
            val a = GLES20.glGetAttribLocation(programa, nombre)
            if (a < 0) return
            GLES20.glEnableVertexAttribArray(a)
            GLES20.glVertexAttribPointer(a, n, tipo, normaliza, Modelo3D.BYTES_VERTICE, desde)
        }
        atributo("aPos", 3, GLES20.GL_FLOAT, false, 0)
        atributo("aNormal", 3, GLES20.GL_BYTE, true, 12)
        atributo("aMaterial", 1, GLES20.GL_UNSIGNED_BYTE, false, 15)
        atributo("aColor", 4, GLES20.GL_UNSIGNED_BYTE, true, 16)
        atributo("aUv", 2, GLES20.GL_BYTE, true, 20)
        atributo("aHuesos", 2, GLES20.GL_UNSIGNED_BYTE, false, 22)
        atributo("aPeso", 1, GLES20.GL_UNSIGNED_BYTE, true, 24)
        cargada = e
    }

    private fun dibujar() {
        if (ancho <= 0 || alto <= 0) return
        if (cargada != escena.etapa) cargar(escena.etapa)
        pose.calcular(t, tristeza, tComer, aleteo, escena.grietas, parpadea = ritmo > 0.95f)

        val aspecto = ancho.toFloat() / alto
        val (cy, radio) = encuadre(escena)
        val lejos = radio / tan(CAMPO * PI.toFloat() / 360f) / min(1f, aspecto)
        val rad = PI.toFloat() / 180f
        val vista = Mat.mul(
            Mat.mover(0f, 0f, -lejos),
            Mat.mul(Mat.girarX(8f * rad), Mat.mul(Mat.girarY((giro - 28f) * rad), Mat.mover(0f, -cy, 0f))),
        )
        fun u(n: String) = GLES20.glGetUniformLocation(programa, n)
        GLES20.glViewport(0, 0, ancho, alto)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUniformMatrix4fv(u("uHuesos[0]"), Hueso.TOTAL, false, pose.huesos, 0)
        GLES20.glUniformMatrix4fv(u("uVista"), 1, false, vista, 0)
        GLES20.glUniformMatrix4fv(u("uProyeccion"), 1, false, Mat.perspectiva(CAMPO, aspecto, 0.1f, 30f), 0)
        GLES20.glUniform1f(u("uParpado"), pose.parpado)
        GLES20.glUniform1f(u("uFiereza"), pose.fiereza)
        GLES20.glUniform1f(u("uGrietas"), escena.grietas.toFloat())
        GLES20.glUniform1f(u("uBrasa"), 0.5f + 0.5f * sin(t * 2.4f))
        GLES20.glUniform1f(u("uLagrima"), if (pose.lagrima) 1f else 0f)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, modelo.totalIndices, GLES20.GL_UNSIGNED_SHORT, 0)
        val error = GLES20.glGetError()
        check(error == GLES20.GL_NO_ERROR) { "GL $error" }
        // Si la superficie ya se fue, onSurfaceTextureDestroyed viene en camino
        EGL14.eglSwapBuffers(display, ventana)
    }

    /** Seguro de llamar más de una vez. No se cierra el display: lo comparten todas las vistas. */
    private fun soltar() {
        if (display == EGL14.EGL_NO_DISPLAY) return
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        if (ventana != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, ventana)
        if (contexto != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, contexto)
        ventana = EGL14.EGL_NO_SURFACE
        contexto = EGL14.EGL_NO_CONTEXT
        display = EGL14.EGL_NO_DISPLAY
        EGL14.eglReleaseThread()
    }

    private companion object {
        const val CAMPO = 26f
        /** Segundos que dura cada bocado. */
        const val BOCADO = 1.2f
    }
}
