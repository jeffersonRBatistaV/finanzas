package com.jeffersonbatista.finanzas.data

import com.jeffersonbatista.finanzas.data.local.AporteAhorro
import com.jeffersonbatista.finanzas.data.local.BaseDatos
import com.jeffersonbatista.finanzas.data.local.Categoria
import com.jeffersonbatista.finanzas.data.local.ConfigValor
import com.jeffersonbatista.finanzas.data.local.Regla
import com.jeffersonbatista.finanzas.data.local.Transaccion
import com.jeffersonbatista.finanzas.data.remote.Api
import com.jeffersonbatista.finanzas.data.remote.CambiosServidor
import com.jeffersonbatista.finanzas.dominio.CATEGORIA_POR_DEFECTO
import com.jeffersonbatista.finanzas.dominio.CATEGORIA_PAGOS_FIJOS
import com.jeffersonbatista.finanzas.dominio.Calculos
import com.jeffersonbatista.finanzas.dominio.Candidato
import com.jeffersonbatista.finanzas.dominio.Cierre
import com.jeffersonbatista.finanzas.dominio.Cierres
import com.jeffersonbatista.finanzas.dominio.Compromiso
import com.jeffersonbatista.finanzas.dominio.Compromisos
import com.jeffersonbatista.finanzas.dominio.Foto
import com.jeffersonbatista.finanzas.dominio.PagoFijo
import com.jeffersonbatista.finanzas.dominio.PagosFijos
import com.jeffersonbatista.finanzas.dominio.RespuestaCompromiso
import com.jeffersonbatista.finanzas.dominio.TipoCompromiso
import com.jeffersonbatista.finanzas.dominio.Duplicados
import com.jeffersonbatista.finanzas.dominio.Presupuesto
import com.jeffersonbatista.finanzas.dominio.Quincena
import com.jeffersonbatista.finanzas.dominio.ReglaComercio
import com.jeffersonbatista.finanzas.dominio.categorizar
import com.jeffersonbatista.finanzas.dominio.normalizar
import com.jeffersonbatista.finanzas.dominio.sinPasarela
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

/** Resultado de anotar un gasto: sirve para decidir alertas. */
data class Anotado(val transaccion: Transaccion, val duplicado: Boolean)

/**
 * Punto único de acceso a los datos. Room es la fuente de verdad;
 * el servidor se alcanza con [sincronizar].
 */
class Repositorio(
    private val db: BaseDatos,
    val prefs: Preferencias,
    private val api: Api,
) {
    private val mutexSync = Mutex()

    // ---------- Lectura ----------

    val categorias: Flow<List<Categoria>> = db.categorias().observar()
    val transacciones: Flow<List<Transaccion>> = db.transacciones().observarTodas()
    val cortes = db.cortes().observar()
    val aportes = db.aportes().observar()
    val config: Flow<Map<String, String>> = db.config().observar().map { l -> l.associate { it.id to it.valor } }
    val presupuesto: Flow<Presupuesto> = config.map { Presupuesto.desde(it) }

    fun transaccionesDe(q: Quincena): Flow<List<Transaccion>> =
        db.transacciones().observarEntre(q.inicio.toString(), q.fin.toString())

    suspend fun presupuestoActual(): Presupuesto =
        Presupuesto.desde(db.config().todas().associate { it.id to it.valor })

    /** Todos los datos de ahora, para cálculos fuera de las pantallas (widget, avisos). */
    suspend fun foto(): Foto = Foto(
        categorias.first(), transacciones.first(), cortes.first(), aportes.first(), metas.first(), config.first(),
    )

    /** El ahorro ahora se confirma: se apaga una sola vez el aporte que el servidor anotaba solo. */
    suspend fun apagarAporteAutomatico() {
        if (prefs.aporteAutomaticoApagado) return
        guardarConfig("ahorro_automatico", "0")
        prefs.aporteAutomaticoApagado = true
    }

    suspend fun asegurarSemilla() {
        if (db.categorias().cuantas() == 0) {
            db.categorias().guardar(Semilla.categorias)
            db.reglas().guardar(Semilla.reglas)
        }
    }

    // ---------- Escritura local ----------

    private fun ahora() = System.currentTimeMillis()

    suspend fun categoriaPara(comercio: String, alias: String = ""): String =
        categorizar(comercio, db.reglas().todas().map { ReglaComercio(it.patron, it.categoriaId) }, alias)

    /**
     * Anota un gasto, reembolso o pago. Categoriza y busca duplicados como el servidor.
     * [id] fijo hace la operación idempotente (útil para notificaciones repetidas).
     */
    suspend fun anotar(
        tipo: String,
        montoCentavos: Long,
        fecha: LocalDate,
        comercio: String,
        categoriaId: String? = null,
        nota: String = "",
        moneda: String = "DOP",
        fuente: String = "manual",
        id: String = UUID.randomUUID().toString(),
    ): Anotado {
        db.transacciones().porId(id)?.let { return Anotado(it, it.duplicadoDe != null) }
        val categoria = categoriaId ?: if (tipo == "pago_tarjeta" || tipo == "ingreso") null else categoriaPara(comercio)
        var duplicadoDe: String? = null
        if (tipo == "gasto") {
            val nuevo = Candidato(id, montoCentavos, moneda, fecha, comercio, "", fuente)
            val cercanos = db.transacciones().candidatosEntre(
                fecha.minusDays(Duplicados.DIAS_TOLERANCIA).toString(),
                fecha.plusDays(Duplicados.DIAS_TOLERANCIA).toString(),
            ).map { Candidato(it.id, it.montoCentavos, it.moneda, LocalDate.parse(it.fecha), it.comercio, it.alias, it.fuente) }
            duplicadoDe = Duplicados.buscarOriginal(nuevo, cercanos, presupuestoActual().tasaUsdDop)?.id
        }
        val t = Transaccion(
            id = id, tipo = tipo, montoCentavos = montoCentavos, moneda = moneda,
            fecha = fecha.toString(), comercio = comercio.trim(), categoriaId = categoria,
            categoriaManual = categoriaId != null, fuente = fuente, duplicadoDe = duplicadoDe,
            nota = nota.trim(), actualizado = ahora(), pendiente = true,
        )
        db.transacciones().guardar(listOf(t))
        return Anotado(t, duplicadoDe != null)
    }

    /** Cambia la categoría; las demás sin categoría del mismo comercio toman la misma. */
    suspend fun cambiarCategoria(t: Transaccion, categoriaId: String) {
        val clave = sinPasarela(normalizar(t.comercio))
        val afectadas = db.transacciones().todas().filter {
            it.id == t.id || (
                clave.length >= 3 && !it.categoriaManual && it.categoriaId == CATEGORIA_POR_DEFECTO &&
                    sinPasarela(normalizar(it.comercio)) == clave
                )
        }
        db.transacciones().guardar(
            afectadas.map { it.copy(nota = if (it.id == t.id) t.nota else it.nota, categoriaId = categoriaId, categoriaManual = true, actualizado = ahora(), pendiente = true) },
        )
    }

    suspend fun editar(t: Transaccion) =
        db.transacciones().guardar(listOf(t.copy(actualizado = ahora(), pendiente = true)))

    suspend fun borrar(t: Transaccion) = editar(t.copy(borrado = true))

    suspend fun restaurar(t: Transaccion) = editar(t.copy(borrado = false))

    val borradas: Flow<List<Transaccion>> = db.transacciones().observarBorradas()

    suspend fun guardarCategoria(c: Categoria) =
        db.categorias().guardar(listOf(c.copy(actualizado = ahora(), pendiente = true)))

    /** Crea una categoría; [palabras] son comercios que irán solos a ella. Devuelve false si el nombre ya existe. */
    suspend fun crearCategoria(nombre: String, topeCentavos: Long?, palabras: List<String>): Boolean {
        val limpio = nombre.trim()
        val cats = db.categorias().todas()
        if (limpio.isEmpty() || cats.any { normalizar(it.nombre) == normalizar(limpio) }) return false
        val corto = normalizar(limpio).lowercase().replace(' ', '_')
        val id = if (corto.isEmpty() || db.categorias().porId(corto) != null) UUID.randomUUID().toString() else corto
        guardarCategoria(Categoria(id, limpio, topeCentavos, (cats.maxOfOrNull { it.orden } ?: 0) + 1))
        db.reglas().guardar(
            palabras.map { normalizar(it) }.filter { it.length >= 3 }.distinct()
                .map { Regla(UUID.randomUUID().toString(), it, id, ahora(), pendiente = true) },
        )
        return true
    }

    /** Borra una categoría. Sus movimientos pasan antes a "Otros": si no, dejarían de contar en los totales. */
    suspend fun borrarCategoria(c: Categoria) {
        if (c.id == CATEGORIA_POR_DEFECTO) return
        db.withTransaction {
            db.transacciones().guardar(
                db.transacciones().todas().mapNotNull { t ->
                    val partes = Calculos.leerPartes(t)
                    val tocaPartes = partes.any { it.categoriaId == c.id }
                    if (t.categoriaId != c.id && !tocaPartes) return@mapNotNull null
                    t.copy(
                        categoriaId = if (t.categoriaId == c.id) CATEGORIA_POR_DEFECTO else t.categoriaId,
                        partes = if (tocaPartes) {
                            Calculos.escribirPartes(partes.map { if (it.categoriaId == c.id) it.copy(categoriaId = CATEGORIA_POR_DEFECTO) else it })
                        } else {
                            t.partes
                        },
                        actualizado = ahora(), pendiente = true,
                    )
                },
            )
            db.reglas().guardar(
                db.reglas().todas().filter { it.categoriaId == c.id }.map { it.copy(borrado = true, actualizado = ahora(), pendiente = true) },
            )
            guardarCategoria(c.copy(borrado = true))
        }
    }

    /** Marca hecho un compromiso: registra el ahorro, el pago de la tarjeta o el pago fijo. */
    suspend fun cumplir(c: Compromiso, hoy: LocalDate) {
        when (c.tipo) {
            TipoCompromiso.AHORRO -> c.metas.forEach { (meta, monto) ->
                val base = "${c.clave}-$meta"
                // Si ya hay un aporte con ese id (subió el objetivo), el resto va aparte en vez de pisarlo
                val id = if (db.aportes().existe(base) > 0) "$base-${UUID.randomUUID()}" else base
                db.aportes().guardar(listOf(AporteAhorro(id, hoy.toString(), monto, "Confirmado", ahora(), pendiente = true, metaId = meta)))
            }
            TipoCompromiso.TARJETA -> anotar("pago_tarjeta", c.falta, hoy, "Pago tarjeta de crédito")
            TipoCompromiso.PAGO_FIJO -> {
                val pf = c.pago ?: return
                val cat = db.categorias().porId(CATEGORIA_PAGOS_FIJOS)
                if (cat == null || cat.borrado) guardarCategoria(Categoria(CATEGORIA_PAGOS_FIJOS, "Pagos fijos", null, 90))
                val id = Compromisos.idPago(pf, c.vence)
                // Si lo borraste antes y ahora lo confirmas, se recupera el mismo
                val previo = db.transacciones().porId(id)
                if (previo != null) editar(previo.copy(borrado = false, montoCentavos = c.falta))
                else anotar("gasto", c.falta, if (c.vence.isBefore(hoy)) c.vence else hoy, pf.nombre, CATEGORIA_PAGOS_FIJOS, id = id)
            }
            TipoCompromiso.SUSCRIPCION -> {}
        }
    }

    suspend fun responder(clave: String, r: RespuestaCompromiso) =
        guardarConfig(Compromisos.PREFIJO_RESPUESTA + clave, Compromisos.escribirRespuesta(r))

    /** Anota a dónde mandaste lo que sobró. Los ids fijos evitan anotarlo dos veces. */
    suspend fun cerrarQuincena(c: Cierre, hoy: LocalDate) {
        if (c.aTarjeta > 0L) anotar("pago_tarjeta", c.aTarjeta, hoy, "Pago tarjeta de crédito", nota = "Sobrante de la quincena", id = c.clave)
        c.aMeta?.let { (meta, monto) ->
            db.aportes().guardar(listOf(AporteAhorro("${c.clave}-$meta", hoy.toString(), monto, "Sobrante de la quincena", ahora(), pendiente = true, metaId = meta)))
        }
        responder(c.clave, RespuestaCompromiso(razon = Cierres.CERRADO))
    }

    suspend fun guardarPagoFijo(p: PagoFijo) = guardarConfig(PagosFijos.PREFIJO + p.id, PagosFijos.escribir(p))

    /** Tras sincronizar: si el banco avisó un pago que ya confirmaste, queda solo el del banco. */
    private suspend fun quitarConfirmadosRepetidos() {
        val pagos = PagosFijos.desde(db.config().todas().associate { it.id to it.valor })
        Compromisos.confirmadosQueSobran(db.transacciones().todas(), pagos).forEach { borrar(it) }
    }

    /** La mascota nace la primera vez; si ya nació (aquí o en otro celular, vía servidor), no se toca. */
    suspend fun nacerMascota(hoy: LocalDate) {
        if (db.config().todas().none { it.id == com.jeffersonbatista.finanzas.dominio.Mascota.CLAVE_NACIO && !it.borrado }) {
            guardarConfig(com.jeffersonbatista.finanzas.dominio.Mascota.CLAVE_NACIO, hoy.toString())
        }
    }

    suspend fun guardarConfig(clave: String, valor: String) =
        db.config().guardar(listOf(ConfigValor(clave, valor, ahora(), pendiente = true)))

    suspend fun aportarAhorro(montoCentavos: Long, fecha: LocalDate, nota: String = "", metaId: String = com.jeffersonbatista.finanzas.data.local.META_EMERGENCIA) =
        db.aportes().guardar(
            listOf(AporteAhorro(UUID.randomUUID().toString(), fecha.toString(), montoCentavos, nota, ahora(), pendiente = true, metaId = metaId)),
        )

    val metas = db.metas().observar()

    suspend fun guardarMeta(m: com.jeffersonbatista.finanzas.data.local.Meta) =
        db.metas().guardar(listOf(m.copy(actualizado = ahora(), pendiente = true)))

    suspend fun transaccionesSinAlertar(): List<Transaccion> = db.transacciones().sinAlertar()

    suspend fun marcarAlertadas(ids: List<String>) {
        if (ids.isNotEmpty()) db.transacciones().marcarAlertadas(ids)
    }

    suspend fun todasLasTransacciones() = db.transacciones().todas()

    suspend fun todasLasCategorias() = db.categorias().todas()

    // ---------- Sincronización ----------

    /**
     * Sube los cambios pendientes y baja los del servidor.
     * Devuelve true si la bajada fue la primera (no se alerta por datos viejos).
     */
    suspend fun sincronizar(): Boolean = mutexSync.withLock {
        check(prefs.configurado) { "Falta configurar el servidor y el token" }
        subir()
        val primera = prefs.ultimaSync == 0L
        val r = api.bajar(prefs.ultimaSync)
        val c = r.cambios
        db.withTransaction {
            if (primera) db.reglas().borrarSemilla()
            val pendTx = db.transacciones().idsPendientes().toSet()
            val previas = db.transacciones().todas().associateBy { it.id }
            db.transacciones().guardar(
                c.transacciones.filter { it.id !in pendTx }.map {
                    it.copy(alertada = primera || previas[it.id]?.alertada == true)
                },
            )
            db.categorias().guardar(c.categorias.filter { f -> db.categorias().pendientes().none { it.id == f.id } })
            db.reglas().guardar(c.reglas.filter { f -> db.reglas().pendientes().none { it.id == f.id } })
            db.cortes().guardar(c.cortes.filter { f -> db.cortes().pendientes().none { it.id == f.id } })
            db.aportes().guardar(c.aportes.filter { f -> db.aportes().pendientes().none { it.id == f.id } })
            db.config().guardar(c.config.filter { f -> db.config().pendientes().none { it.id == f.id } })
            db.metas().guardar(c.metas.filter { f -> db.metas().pendientes().none { it.id == f.id } })
        }
        quitarConfirmadosRepetidos()
        prefs.ultimaSync = r.ahora
        prefs.ponerEstadoSync("Sincronizado " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMM, h:mm a")))
        primera
    }

    private suspend fun subir() {
        val cambios = CambiosServidor(
            categorias = db.categorias().pendientes(),
            reglas = db.reglas().pendientes(),
            transacciones = db.transacciones().pendientes(),
            cortes = db.cortes().pendientes(),
            aportes = db.aportes().pendientes(),
            config = db.config().pendientes(),
            metas = db.metas().pendientes(),
        )
        val total = cambios.categorias.size + cambios.reglas.size + cambios.transacciones.size +
            cambios.cortes.size + cambios.aportes.size + cambios.config.size + cambios.metas.size
        if (total == 0) return
        val r = api.subir(cambios)

        fun aceptados(tabla: String): Set<String> =
            r.resultados[tabla].orEmpty()
                .filter { it["ok"]?.jsonPrimitive?.contentOrNull == "true" }
                .mapNotNull { it["id"]?.jsonPrimitive?.contentOrNull }
                .toSet()

        aceptados("transacciones").let { ok ->
            cambios.transacciones.filter { it.id in ok }.forEach { db.transacciones().marcarEnviada(it.id, it.actualizado) }
        }
        aceptados("categorias").let { ok ->
            cambios.categorias.filter { it.id in ok }.forEach { db.categorias().marcarEnviada(it.id, it.actualizado) }
        }
        aceptados("reglas").let { ok ->
            cambios.reglas.filter { it.id in ok }.forEach { db.reglas().marcarEnviada(it.id, it.actualizado) }
        }
        aceptados("cortes_tarjeta").let { ok ->
            cambios.cortes.filter { it.id in ok }.forEach { db.cortes().marcarEnviada(it.id, it.actualizado) }
        }
        aceptados("aportes_ahorro").let { ok ->
            cambios.aportes.filter { it.id in ok }.forEach { db.aportes().marcarEnviada(it.id, it.actualizado) }
        }
        aceptados("metas").let { ok ->
            cambios.metas.filter { it.id in ok }.forEach { db.metas().marcarEnviada(it.id, it.actualizado) }
        }
        aceptados("config").let { ok ->
            cambios.config.filter { it.id in ok }.forEach { db.config().marcarEnviada(it.id, it.actualizado) }
        }
    }

    suspend fun probarServidor(): Boolean = api.salud()
}
