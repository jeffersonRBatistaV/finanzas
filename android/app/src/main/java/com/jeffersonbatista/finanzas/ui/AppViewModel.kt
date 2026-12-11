package com.jeffersonbatista.finanzas.ui

import android.app.Application
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jeffersonbatista.finanzas.FinanzasApp
import com.jeffersonbatista.finanzas.data.local.Categoria
import com.jeffersonbatista.finanzas.data.local.Transaccion
import com.jeffersonbatista.finanzas.dominio.AlertaInicio
import com.jeffersonbatista.finanzas.dominio.AlertasInicio
import com.jeffersonbatista.finanzas.dominio.Analisis
import com.jeffersonbatista.finanzas.dominio.Compromiso
import com.jeffersonbatista.finanzas.dominio.Compromisos
import com.jeffersonbatista.finanzas.dominio.EstadoLimite
import com.jeffersonbatista.finanzas.dominio.Foto
import com.jeffersonbatista.finanzas.dominio.PagoFijo
import com.jeffersonbatista.finanzas.dominio.Privacidad
import com.jeffersonbatista.finanzas.dominio.RespuestaCompromiso
import com.jeffersonbatista.finanzas.notif.Recordatorios
import com.jeffersonbatista.finanzas.dominio.Calculos
import com.jeffersonbatista.finanzas.dominio.CambioCategoria
import com.jeffersonbatista.finanzas.dominio.Cierre
import com.jeffersonbatista.finanzas.dominio.Cierres
import com.jeffersonbatista.finanzas.dominio.Comercio
import com.jeffersonbatista.finanzas.dominio.Consejo
import com.jeffersonbatista.finanzas.dominio.Consejos
import com.jeffersonbatista.finanzas.dominio.Recurrente
import com.jeffersonbatista.finanzas.dominio.Ritmo
import com.jeffersonbatista.finanzas.dominio.TotalQuincena
import com.jeffersonbatista.finanzas.dominio.normalizar
import com.jeffersonbatista.finanzas.dominio.Presupuesto
import com.jeffersonbatista.finanzas.dominio.Quincena
import com.jeffersonbatista.finanzas.dominio.ResumenPanel
import com.jeffersonbatista.finanzas.sync.Sincronizacion
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Todo lo que muestra la pantalla Análisis. */
data class DatosAnalisis(
    val resumen: ResumenPanel,
    val ritmo: Ritmo,
    /** Gasto acumulado por día de la quincena, hasta hoy. */
    val acumulado: List<Long>,
    val historial: List<TotalQuincena>,
    val comparacion: List<CambioCategoria>,
    val topComercios: List<Comercio>,
    val recurrentes: List<Recurrente>,
    val esActual: Boolean,
    val diario: Map<LocalDate, Long> = emptyMap(),
)

/** Lo que se muestra encima del Panel al abrir la app. */
/** Filtro de Movimientos: gastos sin categoría. No es el id de ninguna categoría. */
const val POR_CLASIFICAR = "?por-clasificar"

sealed interface ModalInicio {
    data class Pregunta(val compromiso: Compromiso, val respuesta: RespuestaCompromiso) : ModalInicio
    data class FinQuincena(val cierre: Cierre, val pospuesto: Int) : ModalInicio
    data class Alertas(val lista: List<AlertaInicio>) : ModalInicio
}

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as FinanzasApp
    private val repo = app.repo
    val prefs = app.prefs

    private val _quincena = MutableStateFlow(Quincena.de(LocalDate.now()))
    val quincena: StateFlow<Quincena> = _quincena.asStateFlow()

    private val _mensaje = MutableStateFlow<String?>(null)
    val mensaje: StateFlow<String?> = _mensaje.asStateFlow()

    private fun <T> kotlinx.coroutines.flow.Flow<T>.estado(inicial: T) =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), inicial)

    val categorias = repo.categorias.estado(emptyList())
    val config = repo.config.estado(emptyMap())
    val presupuesto = repo.presupuesto.estado(Presupuesto())
    val cortes = repo.cortes.estado(emptyList())
    val aportes = repo.aportes.estado(emptyList())
    private val _busqueda = MutableStateFlow("")
    val busqueda: StateFlow<String> = _busqueda.asStateFlow()
    private val _filtroCategoria = MutableStateFlow<String?>(null)
    val filtroCategoria: StateFlow<String?> = _filtroCategoria.asStateFlow()
    fun buscar(texto: String) { _busqueda.value = texto }
    fun filtrarCategoria(id: String?) { _filtroCategoria.value = id }

    /** Movimientos de la quincena; si hay búsqueda, de todo el historial. */
    val movimientos: StateFlow<List<Transaccion>> = combine(
        _quincena.flatMapLatest { repo.transaccionesDe(it) }, repo.transacciones, _busqueda, _filtroCategoria,
    ) { deQuincena, todas, texto, cat ->
        val base = if (texto.isBlank()) deQuincena else {
            val t = normalizar(texto)
            todas.filter { !it.borrado && (normalizar(it.comercio).contains(t) || normalizar(it.nota).contains(t) || normalizar(it.alias).contains(t)) }
                .sortedByDescending { it.fecha }
        }
        if (cat == null) base else if (cat == POR_CLASIFICAR) base.filter { Calculos.porClasificar(it) } else base.filter { t -> t.categoriaId == cat || Calculos.repartir(t).any { it.first == cat } }
    }.estado(emptyList())

    private val _hoy = MutableStateFlow(LocalDate.now())

    /** Todos los datos juntos. Incluye el modo privado porque los textos ya llevan los montos escritos. */
    private val foto: Flow<Foto> = combine(
        combine(repo.categorias, repo.transacciones, repo.cortes) { c, t, k -> Triple(c, t, k) },
        repo.aportes, repo.metas, repo.config, snapshotFlow { Privacidad.oculto },
    ) { (cats, txs, cortes), aportes, metas, config, _ ->
        Foto(cats, txs, cortes, aportes, metas, config)
    }.shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    val resumen: StateFlow<ResumenPanel?> = combine(foto, _quincena, _hoy) { f, q, hoy -> f.resumen(hoy, q) }.estado(null)

    /** Límite de gasto de hoy (siempre de la quincena actual). */
    val limite: StateFlow<EstadoLimite?> = combine(foto, _hoy) { f, hoy -> f.limite(hoy) }.estado(null)

    val consejos: StateFlow<List<Consejo>> = combine(foto, _hoy) { f, hoy -> Consejos.todos(f, hoy) }.estado(emptyList())

    /** Lo apartado en la quincena actual: ahorro, tarjeta, pagos fijos y suscripciones. */
    val compromisos: StateFlow<List<Compromiso>> = combine(foto, _hoy) { f, hoy -> f.compromisos(hoy) }.estado(emptyList())

    /** Lo ya respondido desde que se abrió la app: no se vuelve a preguntar hasta la próxima vez. */
    private val _respondidos = MutableStateFlow<Set<String>>(emptySet())
    private val _alertasCerradas = MutableStateFlow(0)

    val modal: StateFlow<ModalInicio?> = combine(
        foto, _hoy, _respondidos, _alertasCerradas, prefs.estadoSync,
    ) { f, hoy, respondidos, _, estadoSync ->
        val q = Quincena.de(hoy)
        val pregunta = Compromisos.preguntas(f.compromisos(hoy, q), f.compromisos(hoy, q.anterior()), f.config, hoy)
            .firstOrNull { it.clave !in respondidos }
        if (pregunta != null) {
            return@combine ModalInicio.Pregunta(pregunta, Compromisos.leerRespuesta(f.config, pregunta.clave))
        }
        val cierre = Cierres.pendiente(f, hoy)
        if (cierre != null && cierre.clave !in respondidos) {
            return@combine ModalInicio.FinQuincena(cierre, Compromisos.leerRespuesta(f.config, cierre.clave).pospuesto)
        }
        val vistas = prefs.alertasVistas()
        // Con ingresos puestos, los pagos de hoy ya se preguntan: no hace falta recordarlos además
        val recordatorios = Recordatorios.paraAviso(hoy, Recordatorios.lista(f.pagos))
            .filter { (fecha, r) -> !f.hayIngresos || fecha != hoy || listOf("Cobro", "Revisión", "Preparar").any { r.titulo.startsWith(it) } }
            .map { (fecha, r) -> Triple(fecha, r.titulo, r.texto) }
        val sincroniza = !prefs.configurado || estadoSync.startsWith("Sincronizado")
        AlertasInicio.detectar(f, hoy, System.currentTimeMillis(), prefs.ultimaSync.takeIf { !sincroniza }, recordatorios)
            .filter { it.clave !in vistas }
            .takeIf { it.isNotEmpty() }
            ?.let { ModalInicio.Alertas(it) }
    }.estado(null)

    /** Cada vez que la app pasa a primer plano. */
    fun alAbrir() {
        val hoy = LocalDate.now()
        if (_quincena.value == Quincena.de(_hoy.value)) _quincena.value = Quincena.de(hoy)
        _hoy.value = hoy
        _respondidos.value = emptySet()
    }

    fun cumplir(c: Compromiso) {
        _respondidos.value += c.clave
        viewModelScope.launch { repo.cumplir(c, LocalDate.now()); cambioLocal() }
    }

    fun posponer(c: Compromiso) {
        _respondidos.value += c.clave
        viewModelScope.launch {
            val previa = Compromisos.leerRespuesta(config.value, c.clave)
            repo.responder(c.clave, previa.copy(pospuesto = previa.pospuesto + 1, preguntado = LocalDate.now().toString()))
            cambioLocal()
        }
    }

    fun noPude(c: Compromiso, razon: String) {
        _respondidos.value += c.clave
        viewModelScope.launch {
            repo.responder(c.clave, Compromisos.leerRespuesta(config.value, c.clave).copy(razon = razon))
            cambioLocal()
        }
    }

    /** Ya mandaste el sobrante a la tarjeta o a tus metas. */
    fun cerrarQuincena(c: Cierre) {
        _respondidos.value += c.clave
        viewModelScope.launch { repo.cerrarQuincena(c, LocalDate.now()); cambioLocal() }
    }

    /** [definitivo]: no vuelve a preguntar; si no, pregunta al abrir la próxima vez. */
    fun dejarCierre(c: Cierre, definitivo: Boolean) {
        _respondidos.value += c.clave
        viewModelScope.launch {
            val previa = Compromisos.leerRespuesta(config.value, c.clave)
            repo.responder(c.clave, if (definitivo) previa.copy(razon = Cierres.CERRADO) else previa.copy(pospuesto = previa.pospuesto + 1))
            cambioLocal()
        }
    }

    fun alertasVistas(alertas: List<AlertaInicio>) {
        prefs.marcarAlertasVistas(alertas.map { it.clave }, LocalDate.now())
        _alertasCerradas.value++
    }

    val analisis: StateFlow<DatosAnalisis?> = combine(foto, _quincena, _hoy) { f, q, hoy ->
        val r = f.resumen(hoy, q)
        val txs = f.transacciones
        val p = f.presupuesto
        val ritmo = Analisis.ritmo(q, hoy, r.gastado, r.ingreso + r.ingresosExtra - r.apartado)
        val diario = Analisis.porDia(txs, q, p.tasaUsdDop)
        var suma = 0L
        val acumulado = (0 until ritmo.diasTranscurridos).map { i -> suma += diario[q.inicio.plusDays(i.toLong())] ?: 0; suma }
        val comparacion = Analisis.comparacion(f.categorias, txs, q, p.tasaUsdDop)
        val recurrentes = Analisis.recurrentes(txs, p.tasaUsdDop, hoy)
        DatosAnalisis(
            r, ritmo, acumulado,
            Analisis.historial(txs, q, p),
            comparacion,
            Analisis.topComercios(txs, q, p.tasaUsdDop),
            recurrentes,
            q.contiene(hoy),
            diario,
        )
    }.estado(null)

    fun quincenaAnterior() { _quincena.value = _quincena.value.anterior() }
    fun quincenaSiguiente() { _quincena.value = _quincena.value.siguiente() }
    fun quincenaActual() { _quincena.value = Quincena.de(LocalDate.now()) }
    fun mensajeVisto() { _mensaje.value = null }

    private fun cambioLocal() {
        Sincronizacion.pronto(app)
        viewModelScope.launch { com.jeffersonbatista.finanzas.widget.WidgetFinanzas.actualizar(app) }
    }

    fun alternarPrivacidad() {
        val nuevo = !com.jeffersonbatista.finanzas.dominio.Privacidad.oculto
        com.jeffersonbatista.finanzas.dominio.Privacidad.oculto = nuevo
        prefs.ocultarMontos = nuevo
        viewModelScope.launch { com.jeffersonbatista.finanzas.widget.WidgetFinanzas.actualizar(app) }
    }

    /** Escribe el CSV en la caché y devuelve el Intent para compartirlo. */
    fun exportarCsv(alListo: (android.content.Intent) -> Unit) = viewModelScope.launch {
        try {
            val texto = com.jeffersonbatista.finanzas.data.Exportar.csv(repo.todasLasTransacciones(), repo.todasLasCategorias())
            val archivo = java.io.File(app.cacheDir, "exportes/finanzas-${LocalDate.now()}.csv")
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                archivo.parentFile?.mkdirs()
                archivo.writeText(texto, Charsets.UTF_8)
            }
            val uri = androidx.core.content.FileProvider.getUriForFile(app, "${app.packageName}.archivos", archivo)
            val enviar = android.content.Intent(android.content.Intent.ACTION_SEND)
                .setType("text/csv")
                .putExtra(android.content.Intent.EXTRA_STREAM, uri)
                .putExtra(android.content.Intent.EXTRA_SUBJECT, "Movimientos de Finanzas")
                .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            alListo(android.content.Intent.createChooser(enviar, "Exportar movimientos"))
        } catch (e: Exception) {
            _mensaje.value = "No se pudo exportar: ${e.message}"
        }
    }

    fun anotar(tipo: String, monto: Long, fecha: LocalDate, comercio: String, categoriaId: String?, nota: String) =
        viewModelScope.launch {
            val r = repo.anotar(tipo, monto, fecha, comercio, categoriaId, nota)
            app.alertas.revisarNuevas()
            if (r.duplicado) _mensaje.value = "Parece el mismo gasto que uno ya registrado: no se cuenta dos veces."
            cambioLocal()
        }

    /** Cambia un movimiento anotado a mano. */
    fun corregir(t: Transaccion, tipo: String, monto: Long, fecha: LocalDate, comercio: String, categoriaId: String?, nota: String) =
        viewModelScope.launch {
            val lleva = tipo == "gasto" || tipo == "reembolso"
            repo.editar(
                t.copy(
                    tipo = tipo, montoCentavos = monto, fecha = fecha.toString(), comercio = comercio.trim(), nota = nota.trim(),
                    categoriaId = if (lleva) categoriaId ?: repo.categoriaPara(comercio) else null,
                    categoriaManual = lleva && categoriaId != null && (t.categoriaManual || categoriaId != t.categoriaId),
                ),
            )
            cambioLocal()
        }

    /** Deja a la vista solo los gastos por clasificar de la quincena. */
    fun verPorClasificar() { _busqueda.value = ""; _filtroCategoria.value = POR_CLASIFICAR }

    fun cambiarCategoria(t: Transaccion, categoriaId: String) = viewModelScope.launch {
        repo.cambiarCategoria(t, categoriaId); cambioLocal()
    }

    fun dividir(t: Transaccion, partes: List<com.jeffersonbatista.finanzas.data.local.Parte>) = viewModelScope.launch {
        repo.editar(t.copy(partes = Calculos.escribirPartes(partes))); cambioLocal()
    }

    fun editarNota(t: Transaccion, nota: String) = viewModelScope.launch { repo.editar(t.copy(nota = nota)); cambioLocal() }

    private val _deshacer = MutableStateFlow<Transaccion?>(null)
    /** Último movimiento borrado, para ofrecer "Deshacer". */
    val deshacer: StateFlow<Transaccion?> = _deshacer.asStateFlow()
    fun deshacerVisto() { _deshacer.value = null }

    val borradas = repo.borradas.estado(emptyList())

    fun borrar(t: Transaccion) = viewModelScope.launch { repo.borrar(t); _deshacer.value = t; cambioLocal() }

    fun restaurar(t: Transaccion) = viewModelScope.launch {
        repo.restaurar(t)
        _mensaje.value = "Movimiento recuperado"
        cambioLocal()
    }

    fun guardarCategoria(c: Categoria) = viewModelScope.launch { repo.guardarCategoria(c); cambioLocal() }

    fun crearCategoria(nombre: String, tope: Long?, comercios: List<String>) = viewModelScope.launch {
        if (!repo.crearCategoria(nombre, tope, comercios)) _mensaje.value = "Ya existe una categoría con ese nombre."
        cambioLocal()
    }

    fun borrarCategoria(c: Categoria) = viewModelScope.launch { repo.borrarCategoria(c); cambioLocal() }

    fun guardarPagoFijo(p: PagoFijo) = viewModelScope.launch { repo.guardarPagoFijo(p); cambioLocal() }

    fun guardarConfig(clave: String, valor: String) = viewModelScope.launch {
        repo.guardarConfig(clave, valor); cambioLocal()
    }

    val metas: StateFlow<List<com.jeffersonbatista.finanzas.dominio.EstadoMeta>> =
        combine(repo.metas, repo.aportes, repo.presupuesto) { m, a, p -> Calculos.metas(m, a, p, LocalDate.now()) }
            .estado(emptyList())

    fun guardarMeta(id: String?, nombre: String, meta: Long, aporte: Long, orden: Int) = viewModelScope.launch {
        val nuevoId = id ?: java.util.UUID.randomUUID().toString()
        repo.guardarMeta(com.jeffersonbatista.finanzas.data.local.Meta(nuevoId, nombre.trim(), meta, aporte, orden))
        // El fondo de emergencia también vive en la configuración (lo usa el servidor en el resumen)
        if (nuevoId == com.jeffersonbatista.finanzas.data.local.META_EMERGENCIA) {
            repo.guardarConfig("meta_ahorro", (meta / 100).toString())
            repo.guardarConfig("aporte_ahorro_mensual", (aporte / 100).toString())
        }
        cambioLocal()
    }

    fun borrarMeta(m: com.jeffersonbatista.finanzas.data.local.Meta) = viewModelScope.launch {
        repo.guardarMeta(m.copy(borrado = true)); cambioLocal()
    }

    fun aportarAhorro(monto: Long, fecha: LocalDate, metaId: String = com.jeffersonbatista.finanzas.data.local.META_EMERGENCIA) = viewModelScope.launch {
        repo.aportarAhorro(monto, fecha, metaId = metaId); cambioLocal()
    }

    val actualizador = app.actualizador
    private val _nuevaVersion = MutableStateFlow<com.jeffersonbatista.finanzas.data.remote.InfoVersion?>(null)
    val nuevaVersion: StateFlow<com.jeffersonbatista.finanzas.data.remote.InfoVersion?> = _nuevaVersion.asStateFlow()
    private val _actualizando = MutableStateFlow(false)
    val actualizando: StateFlow<Boolean> = _actualizando.asStateFlow()

    fun buscarActualizacion(instalarSiHay: Boolean = false) = viewModelScope.launch {
        if (!prefs.configurado) {
            _mensaje.value = "Configura el servidor y el token primero."
            return@launch
        }
        try {
            val v = actualizador.disponible()
            _nuevaVersion.value = v
            if (v == null) _mensaje.value = "Tienes la última versión (${actualizador.nombreActual})"
            else if (instalarSiHay) instalarActualizacion()
        } catch (e: Exception) {
            _mensaje.value = "No se pudo buscar la actualización: ${e.message}"
        }
    }

    fun instalarActualizacion() = viewModelScope.launch {
        val v = _nuevaVersion.value ?: return@launch
        if (!actualizador.puedeInstalar()) {
            _mensaje.value = "Permite \"Instalar apps desconocidas\" para Finanzas y vuelve a tocar Instalar."
            actualizador.pedirPermisoInstalar()
            return@launch
        }
        _actualizando.value = true
        try {
            actualizador.instalar(v)
        } catch (e: Exception) {
            _mensaje.value = "No se pudo bajar la actualización: ${e.message}"
        } finally {
            _actualizando.value = false
        }
    }

    private val _usoIa = MutableStateFlow<com.jeffersonbatista.finanzas.data.remote.UsoIa?>(null)
    val usoIa: StateFlow<com.jeffersonbatista.finanzas.data.remote.UsoIa?> = _usoIa.asStateFlow()

    fun cargarUsoIa() = viewModelScope.launch {
        if (!prefs.configurado) return@launch
        _usoIa.value = try {
            com.jeffersonbatista.finanzas.data.remote.Api({ prefs.servidor }, { prefs.token }).usoIa()
        } catch (_: Exception) {
            null
        }
    }

    fun guardarServidor(url: String, token: String) {
        prefs.servidor = url
        if (token.isNotBlank()) prefs.token = token
        sincronizarAhora()
    }

    fun sincronizarAhora() = viewModelScope.launch {
        if (!prefs.configurado) {
            _mensaje.value = "Configura la dirección (https://) y el token en Ajustes."
            return@launch
        }
        _mensaje.value = try {
            val primera = repo.sincronizar()
            app.alertas.revisarNuevas(silencioso = primera)
            com.jeffersonbatista.finanzas.widget.WidgetFinanzas.actualizar(app)
            "Sincronizado"
        } catch (e: Exception) {
            prefs.ponerEstadoSync("Error: ${e.message}")
            "No se pudo sincronizar: ${e.message}"
        }
    }
}
