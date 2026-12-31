package com.jeffersonbatista.finanzas.data.remote

import com.jeffersonbatista.finanzas.data.local.AporteAhorro
import com.jeffersonbatista.finanzas.data.local.Categoria
import com.jeffersonbatista.finanzas.data.local.ConfigValor
import com.jeffersonbatista.finanzas.data.local.CorteTarjeta
import com.jeffersonbatista.finanzas.data.local.Regla
import com.jeffersonbatista.finanzas.data.local.Transaccion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class ErrorApi(mensaje: String, val codigo: Int = 0) : IOException(mensaje), com.jeffersonbatista.finanzas.dominio.ErrorClaro

@Serializable
data class CambiosServidor(
    val categorias: List<Categoria> = emptyList(),
    val reglas: List<Regla> = emptyList(),
    val transacciones: List<Transaccion> = emptyList(),
    @kotlinx.serialization.SerialName("cortes_tarjeta") val cortes: List<CorteTarjeta> = emptyList(),
    @kotlinx.serialization.SerialName("aportes_ahorro") val aportes: List<AporteAhorro> = emptyList(),
    val config: List<ConfigValor> = emptyList(),
    val metas: List<com.jeffersonbatista.finanzas.data.local.Meta> = emptyList(),
)

@Serializable
data class InfoVersion(
    @kotlinx.serialization.SerialName("version_code") val versionCode: Int,
    @kotlinx.serialization.SerialName("version_name") val versionName: String,
    val sha256: String,
    val tamano: Long = 0,
)

@Serializable
data class UsoIa(
    val activa: Boolean = false,
    @kotlinx.serialization.SerialName("llamadas_hoy") val llamadasHoy: Int = 0,
    @kotlinx.serialization.SerialName("llamadas_mes") val llamadasMes: Int = 0,
    @kotlinx.serialization.SerialName("tokens_entrada_mes") val tokensEntradaMes: Long = 0,
    @kotlinx.serialization.SerialName("tokens_salida_mes") val tokensSalidaMes: Long = 0,
)

@Serializable
data class RespuestaBajada(val ahora: Long, val cambios: CambiosServidor)

@Serializable
data class RespuestaSubida(val ahora: Long, val resultados: Map<String, List<JsonObject>> = emptyMap())

/** Cliente HTTP mínimo para el servidor. Solo HTTPS y con token. */
class Api(private val base: () -> String, private val token: () -> String) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val tipoJson = "application/json".toMediaType()

    private fun peticion(ruta: String): Request.Builder {
        val url = base()
        if (!url.startsWith("https://")) throw ErrorApi("El servidor debe usar https://")
        return Request.Builder().url(url + ruta).header("Authorization", "Bearer ${token()}")
    }

    private suspend fun ejecutar(req: Request): String = withContext(Dispatchers.IO) {
        http.newCall(req).execute().use { r ->
            val cuerpo = r.body?.string().orEmpty()
            if (!r.isSuccessful) {
                val msg = when (r.code) {
                    401 -> "El token no es válido. Revísalo en Ajustes"
                    503 -> "El servidor no tiene token configurado"
                    else -> "El servidor falló (${r.code}). Inténtalo en unos minutos"
                }
                throw ErrorApi(msg, r.code)
            }
            cuerpo
        }
    }

    suspend fun salud(): Boolean {
        val txt = ejecutar(peticion("/salud").get().build())
        return JSON.parseToJsonElement(txt).jsonObject["ok"]?.toString() == "true"
    }

    suspend fun bajar(desde: Long): RespuestaBajada =
        JSON.decodeFromString(ejecutar(peticion("/sync?desde=$desde").get().build()))

    suspend fun subir(cambios: CambiosServidor): RespuestaSubida {
        val cuerpo = """{"cambios":${JSON.encodeToString(CambiosServidor.serializer(), cambios)}}"""
        return JSON.decodeFromString(ejecutar(peticion("/sync").post(cuerpo.toRequestBody(tipoJson)).build()))
    }

    /**
     * Reenvía la conversación a la IA por el servidor (ahí está la clave y el tope diario).
     * Devuelve el mensaje de la IA (texto y/o llamadas a herramientas) y cuántos mensajes quedan hoy.
     */
    suspend fun chat(mensajes: kotlinx.serialization.json.JsonArray, herramientas: List<JsonObject>, nuevo: Boolean): Pair<JsonObject, Int> =
        withContext(Dispatchers.IO) {
            val cuerpo = kotlinx.serialization.json.buildJsonObject {
                put("mensajes", mensajes)
                put("herramientas", kotlinx.serialization.json.JsonArray(herramientas))
                put("nuevo", kotlinx.serialization.json.JsonPrimitive(nuevo))
            }.toString()
            val lento = http.newBuilder().readTimeout(2, TimeUnit.MINUTES).build()
            lento.newCall(peticion("/ia/chat").post(cuerpo.toRequestBody(tipoJson)).build()).execute().use { r ->
                val txt = r.body?.string().orEmpty()
                if (!r.isSuccessful) {
                    val detalle = runCatching { JSON.parseToJsonElement(txt).jsonObject["detail"]?.toString()?.trim('"') }.getOrNull()
                    throw ErrorApi(
                        when (r.code) {
                            401 -> "El token no es válido. Revísalo en Ajustes"
                            else -> detalle ?: "El servidor falló (${r.code}). Inténtalo en unos minutos"
                        },
                        r.code,
                    )
                }
                val o = JSON.parseToJsonElement(txt).jsonObject
                val mensaje = o["mensaje"]?.jsonObject ?: throw ErrorApi("Respuesta vacía de la IA")
                val restantes = o["restantes"]?.toString()?.toIntOrNull() ?: 0
                mensaje to restantes
            }
        }

    suspend fun usoIa(): UsoIa = JSON.decodeFromString(ejecutar(peticion("/ia").get().build()))

    /** Última versión publicada en el servidor, o null si aún no hay ninguna. */
    suspend fun version(): InfoVersion? = try {
        JSON.decodeFromString(ejecutar(peticion("/app/version").get().build()))
    } catch (e: ErrorApi) {
        if (e.codigo == 404) null else throw e
    }

    /** Baja el APK a [destino] y devuelve su SHA-256 en hexadecimal. */
    suspend fun bajarApk(destino: java.io.File): String = withContext(Dispatchers.IO) {
        val lento = http.newBuilder().readTimeout(2, TimeUnit.MINUTES).build()
        lento.newCall(peticion("/app/apk").get().build()).execute().use { r ->
            if (!r.isSuccessful) throw ErrorApi("El servidor falló (${r.code}). Inténtalo en unos minutos", r.code)
            val md = java.security.MessageDigest.getInstance("SHA-256")
            destino.parentFile?.mkdirs()
            r.body!!.byteStream().use { entrada ->
                destino.outputStream().use { salida ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = entrada.read(buf)
                        if (n < 0) break
                        md.update(buf, 0, n)
                        salida.write(buf, 0, n)
                    }
                }
            }
            md.digest().joinToString("") { "%02x".format(it) }
        }
    }

    companion object {
        val JSON = Json {
            ignoreUnknownKeys = true
            explicitNulls = true
            encodeDefaults = true
        }
    }
}
