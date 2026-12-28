package com.jeffersonbatista.finanzas.ui.pantallas

import androidx.compose.ui.unit.em
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.Button
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.jeffersonbatista.finanzas.ui.tema.colorDeCategoria
import com.jeffersonbatista.finanzas.ui.tema.iconoCategoria
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeffersonbatista.finanzas.dominio.Compromiso
import com.jeffersonbatista.finanzas.dominio.Consejo
import com.jeffersonbatista.finanzas.dominio.Consejos
import com.jeffersonbatista.finanzas.dominio.EstadoCategoria
import com.jeffersonbatista.finanzas.dominio.EstadoLimite
import com.jeffersonbatista.finanzas.dominio.Nivel
import com.jeffersonbatista.finanzas.dominio.PagosFijos
import com.jeffersonbatista.finanzas.dominio.ResumenPanel
import com.jeffersonbatista.finanzas.dominio.Tono
import com.jeffersonbatista.finanzas.dominio.pesos
import com.jeffersonbatista.finanzas.dominio.pesosEnteros
import com.jeffersonbatista.finanzas.notif.Recordatorios
import com.jeffersonbatista.finanzas.ui.AppViewModel
import com.jeffersonbatista.finanzas.ui.tema.Bricolage
import com.jeffersonbatista.finanzas.ui.tema.BricolageEstrecha
import com.jeffersonbatista.finanzas.ui.tema.ColoresNivel
import com.jeffersonbatista.finanzas.ui.tema.Guilloche
import com.jeffersonbatista.finanzas.ui.tema.Mar
import com.jeffersonbatista.finanzas.ui.tema.Pista
import com.jeffersonbatista.finanzas.ui.tema.vidrio
import com.jeffersonbatista.finanzas.ui.tema.vidrioSol
import java.time.LocalDate

@Composable
fun PantallaPanel(vm: AppViewModel, ir: (String) -> Unit, padding: PaddingValues) {
    val r by vm.resumen.collectAsStateWithLifecycle()
    val estado by vm.prefs.estadoSync.collectAsStateWithLifecycle()
    val consejos by vm.consejos.collectAsStateWithLifecycle()
    val limite by vm.limite.collectAsStateWithLifecycle()
    val compromisos by vm.compromisos.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    // Si te quedaste viendo otra quincena en Movimientos, el Panel siempre habla de la de hoy
    LaunchedEffect(Unit) { vm.quincenaActual() }
    val resumen = r ?: return Esqueleto(padding)
    val hoy = LocalDate.now()

    Refrescable(vm, padding.calculateTopPadding()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { com.jeffersonbatista.finanzas.ui.mascota.TarjetaMascota(vm) { ir("mascota") } }
            item { TarjetaPrincipal(resumen, limite?.takeIf { it.activo && resumen.quincena.contiene(hoy) }, compromisos, estado, ir) }
            if (resumen.sinCategoria > 0) {
                item {
                    Row(
                        Modifier.fillMaxWidth().vidrioSol().padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (resumen.sinCategoria == 1) "1 gasto por clasificar" else "${resumen.sinCategoria} gastos por clasificar",
                            Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(onClick = { vm.verPorClasificar(); ir("movimientos") }) { Text("Revisar") }
                    }
                }
            }
            item {
                Tarjeta("Topes de la quincena", accion = "Editar", alAccionar = { ir("ajustes/categorias") }) {
                    // Primero lo que está más cerca de pasarse
                    val visibles = resumen.categorias.filter { it.categoria.topeCentavos != null || it.gastadoCentavos > 0L }
                        .sortedByDescending { it.porcentaje ?: 0.0 }
                    if (visibles.isEmpty()) Text("Ponle un tope a una categoría para que la app te avise antes de pasarte.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) { visibles.forEach { FilaTope(it) } }
                }
            }
            item { TarjetaConsejos(consejos, hoy) { ir("analisis") } }
            item {
                Tarjeta("Próximos pagos y recordatorios") {
                    Recordatorios.proximosDesde(hoy, lista = Recordatorios.lista(PagosFijos.desde(config))).forEach { (cuando, rec) ->
                        Fila(rec.titulo, fechaCorta(cuando.toLocalDate()))
                    }
                }
            }
        }
    }
}

@Composable
private fun TarjetaPrincipal(r: ResumenPanel, l: EstadoLimite?, compromisos: List<Compromiso>, estado: String, ir: (String) -> Unit) {
    var detalle by rememberSaveable { mutableStateOf(false) }
    val cobro = diaSemana(r.quincena.fin.plusDays(1))
    val sinIngresos = r.ingreso + r.ingresosExtra == 0L
    val grande = if (sinIngresos) r.gastado else l?.quedaHoy ?: r.disponible
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))) {
        Guilloche(Modifier.align(Alignment.TopEnd).offset(x = 70.dp, y = (-70).dp).size(230.dp))
        Column(Modifier.fillMaxWidth().vidrio(30.dp).padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                when {
                    sinIngresos -> "Has gastado"
                    grande < 0L -> if (l != null) "Hoy te pasaste por" else "Te pasaste por"
                    l == null -> "Te quedan para gastar"
                    grande < 100L -> "Hoy no gastes más"
                    else -> "Hoy puedes gastar"
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            CifraGrande(kotlin.math.abs(grande), if (grande < 0L) ColoresNivel.excedido else MaterialTheme.colorScheme.onSurface)
            Text(
                when {
                    sinIngresos || (l == null && grande < 0L) -> "El próximo cobro es el $cobro."
                    l == null -> "hasta el cobro del $cobro"
                    l.libre < 0L -> "Te faltan ${pesosEnteros(-l.libre)} para llegar al cobro del $cobro."
                    else -> "Te quedan ${pesosEnteros(l.libre)} hasta el cobro del $cobro."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            if (l != null) {
                listOfNotNull(
                    "Mañana podrás gastar ${pesosEnteros(l.limiteManana)}.".takeIf { l.pasado && l.diasRestantes > 1 },
                    when {
                        l.pasado -> null
                        l.racha > 1 && l.alcancia >= 100L -> "Llevas ${l.racha} días seguidos dentro del límite y has guardado ${pesosEnteros(l.alcancia)}."
                        l.racha > 1 -> "Llevas ${l.racha} días seguidos dentro del límite."
                        l.alcancia >= 100L -> "Has guardado ${pesosEnteros(l.alcancia)} por gastar menos."
                        else -> null
                    },
                ).forEach {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = if (l.pasado) ColoresNivel.excedido else ColoresNivel.ok)
                }
            }
            Box(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Datos(listOf("Entró" to r.ingreso + r.ingresosExtra, "Apartado" to r.apartado, "Gastado" to r.gastado).map { (n, c) -> n to pesosEnteros(c) })
            }
            if (detalle) {
                Fila("Cobro del ${r.quincena.diaCobro}", pesos(r.ingreso, compacto = true))
                if (r.ingresosExtra > 0L) Fila("Otros ingresos", "+" + pesos(r.ingresosExtra, compacto = true))
                if (l != null) compromisos.filter { it.apartado > 0L }.forEach { Fila(it.titulo, "-" + pesos(it.apartado, compacto = true)) }
                else if (r.apartado > 0L) Fila("Ahorro y pagos", "-" + pesos(r.apartado, compacto = true))
                Fila("Gastado", "-" + pesos(r.gastado, compacto = true))
                Fila("Queda", pesos(r.disponible, compacto = true), destacado = true)
                if (l != null) {
                    Text(
                        "Se reparte entre los ${l.diasRestantes} días que faltan. Lo que no gastes hoy no sube el límite de mañana: se guarda.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (r.ingreso == 0L) {
                Text(
                    "Con tus cobros la app calcula cuánto puedes gastar cada día.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = { ir("ajustes/dinero") }, modifier = Modifier.fillMaxWidth()) { Text("Poner mis cobros") }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(estado, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    if (detalle) "Ocultar" else "¿De dónde sale?",
                    Modifier.clickable { detalle = !detalle }.padding(start = 8.dp, top = 12.dp, bottom = 12.dp),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** "RD$" pequeño y la cifra enorme y estrecha, como en un billete. Se achica si no cabe. */
@Composable
private fun CifraGrande(centavos: Long, color: Color) {
    val numero = pesosEnteros(centavos).removePrefix("RD$")
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val medidor = rememberTextMeasurer()
        val base = TextStyle(fontFamily = BricolageEstrecha, fontWeight = FontWeight.Bold, letterSpacing = 0.015.em)
        val libre = with(LocalDensity.current) { (maxWidth - 56.dp).roundToPx() }
        val tamano = remember(numero, libre) {
            (64 downTo 28 step 4).firstOrNull { medidor.measure(numero, base.copy(fontSize = it.sp), softWrap = false).size.width <= libre } ?: 28
        }
        Row {
            Text("RD$", Modifier.alignByBaseline().padding(end = 6.dp), fontFamily = Bricolage, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, color = Mar)
            Text(numero, Modifier.alignByBaseline(), style = base.copy(fontSize = tamano.sp, lineHeight = (tamano + 4).sp), color = color, maxLines = 1, softWrap = false)
        }
    }
}

/** Cifras lado a lado, todas del mismo tamaño: el mayor en que cabe la más larga. */
@Composable
private fun Datos(datos: List<Pair<String, String>>) {
    val medidor = rememberTextMeasurer()
    val base = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight.SemiBold)
    val hueco = 10.dp
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val ancho = with(LocalDensity.current) { ((maxWidth - hueco * (datos.size - 1)) / datos.size).roundToPx() }
        val tam = listOf(16, 15, 14, 13, 12, 11).firstOrNull { t ->
            datos.all { (_, v) -> medidor.measure(v, base.copy(fontSize = t.sp), softWrap = false, maxLines = 1).size.width <= ancho }
        } ?: 11
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(hueco)) {
            datos.forEach { (nombre, valor) ->
                Column(Modifier.weight(1f)) {
                    Text(nombre, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(valor, style = base.copy(fontSize = tam.sp), maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun FilaTope(e: EstadoCategoria) {
    val tope = e.categoria.topeCentavos
    val suave = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Medalla(iconoCategoria(e.categoria.id), colorDeCategoria(e.categoria.id))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    e.categoria.nombre, Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(pesosEnteros(e.gastadoCentavos), fontFamily = Bricolage, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1)
            }
            if (tope != null) {
                BarraFina(((e.porcentaje ?: 0.0) / 100).toFloat(), ColoresNivel.de(e.nivel))
                val queda = tope - e.gastadoCentavos
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        when {
                            queda < 0L -> "${pesosEnteros(-queda)} de más"
                            queda == 0L -> "Llegaste al tope"
                            else -> "Quedan ${pesosEnteros(queda)}"
                        },
                        Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                        color = if (e.nivel == Nivel.OK) suave else ColoresNivel.de(e.nivel),
                    )
                    Text("de ${pesosEnteros(tope)}", style = MaterialTheme.typography.bodySmall, color = suave)
                }
            } else {
                Text("Sin tope", style = MaterialTheme.typography.bodySmall, color = suave)
            }
        }
    }
}

/** Barra de progreso. Se mueve cuando el valor cambia, no al entrar. */
@Composable
fun BarraFina(progreso: Float, color: Color, alto: Dp = 6.dp) {
    val lleno by animateFloatAsState(progreso.coerceIn(0f, 1f), tween(500), label = "barra")
    Box(Modifier.fillMaxWidth().height(alto).background(Pista, CircleShape)) {
        Box(Modifier.fillMaxWidth(lleno).fillMaxHeight().background(color, CircleShape))
    }
}

@Composable
private fun TarjetaConsejos(todos: List<Consejo>, hoy: LocalDate, verAnalisis: () -> Unit) {
    var vuelta by rememberSaveable { mutableIntStateOf(0) }
    Tarjeta("Consejos para ti") {
        if (todos.isEmpty()) {
            Text(
                "Aparecerán cuando haya más gastos que comparar.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Consejos.elegir(todos, hoy, vuelta).forEach { c ->
            Row {
                Box(
                    Modifier.padding(top = 7.dp, end = 10.dp).size(7.dp).background(
                        when (c.tono) {
                            Tono.BUENO -> ColoresNivel.ok
                            Tono.ALERTA -> ColoresNivel.excedido
                            Tono.NEUTRO -> Mar
                        },
                        CircleShape,
                    ),
                )
                Text(c.texto, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = verAnalisis, contentPadding = PaddingValues(0.dp)) { Text("Ver análisis") }
            if (todos.size > Consejos.A_LA_VEZ) {
                TextButton(onClick = { vuelta++ }, contentPadding = PaddingValues(0.dp)) { Text("Otros consejos") }
            }
        }
    }
}
