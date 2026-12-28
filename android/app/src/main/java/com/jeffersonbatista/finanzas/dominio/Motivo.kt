package com.jeffersonbatista.finanzas.dominio

import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** Error cuyo mensaje ya está escrito para la persona. */
interface ErrorClaro

/** Por qué falló algo y qué hacer, sin el texto técnico del sistema. */
fun motivo(e: Throwable): String = when (e) {
    is ErrorClaro -> e.message?.trimEnd('.')?.plus(".") ?: "Algo falló. Inténtalo otra vez."
    is UnknownHostException -> "No hay internet o la dirección del servidor no existe."
    is ConnectException -> "El servidor no responde. Inténtalo en unos minutos."
    is SocketTimeoutException -> "El servidor tardó demasiado. Inténtalo otra vez."
    is SSLException -> "La conexión con el servidor no es segura. Revisa la dirección."
    is IOException -> "Se cortó la conexión. Inténtalo otra vez."
    else -> "Algo falló. Inténtalo otra vez."
}
