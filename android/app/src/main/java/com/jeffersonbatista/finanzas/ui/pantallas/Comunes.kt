package com.jeffersonbatista.finanzas.ui.pantallas

import androidx.compose.runtime.DisposableEffect
import android.view.ViewTreeObserver
import android.view.WindowManager
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.jeffersonbatista.finanzas.dominio.Quincena
import com.jeffersonbatista.finanzas.ui.tema.Bricolage
import com.jeffersonbatista.finanzas.ui.tema.vidrio
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

val ES: Locale = Locale.forLanguageTag("es-DO")
private val CORTA = DateTimeFormatter.ofPattern("d MMM", ES)
private val DIA_SEMANA = DateTimeFormatter.ofPattern("EEEE d", ES)
private val LARGA = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", ES)

fun fechaCorta(d: LocalDate): String = d.format(CORTA).replace(".", "")

/** "lunes 15" */
fun diaSemana(d: LocalDate): String = d.format(DIA_SEMANA).replace(' ', '\u00a0')

/** "30 nov al 14 dic" */
fun rango(q: Quincena): String = "${fechaCorta(q.inicio)} al ${fechaCorta(q.fin)}"

fun fechaLarga(d: LocalDate): String = d.format(LARGA).replaceFirstChar { it.uppercase() }

@Composable
fun Tarjeta(titulo: String? = null, modifier: Modifier = Modifier, accion: String? = null, alAccionar: () -> Unit = {}, contenido: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().vidrio().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (titulo != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(titulo, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (accion != null) {
                    Text(
                        accion, Modifier.clickable(onClick = alAccionar).padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        contenido()
    }
}

/** Altura de la pantalla (px) donde empiezan los botones del teléfono, medida en la ventana principal. */
val LocalInicioBotones = compositionLocalOf<() -> Int> { { Int.MAX_VALUE } }

/**
 * Lo que esta ventana se mete debajo de los botones del teléfono. Un modal vive en su propia ventana: en unos
 * Android termina encima de los botones y en otros debajo, y no siempre lo informa. Por eso se mide.
 */
@Composable
private fun Modifier.librar(informadas: WindowInsets): Modifier {
    val vista = LocalView.current
    val inicioBotones by rememberUpdatedState(LocalInicioBotones.current)
    var solape by remember { mutableIntStateOf(0) }
    return onGloballyPositioned {
        val p = IntArray(2)
        vista.getLocationOnScreen(p)
        solape = (p[1] + vista.height - inicioBotones()).coerceAtLeast(0)
    }.windowInsetsPadding(informadas.union(WindowInsets(0, 0, 0, solape)))
}

/**
 * El teclado, medido en la raíz de la ventana. En Android 15 la ventana de un modal no siempre le
 * informa a Compose que salió el teclado, y los botones quedaban detrás.
 */
@Composable
private fun teclado(): WindowInsets {
    val vista = LocalView.current
    var alto by remember { mutableIntStateOf(0) }
    DisposableEffect(vista) {
        @Suppress("DEPRECATION")
        (vista.parent as? DialogWindowProvider)?.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        val alDibujar = ViewTreeObserver.OnPreDrawListener {
            alto = ViewCompat.getRootWindowInsets(vista)?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
            true
        }
        vista.viewTreeObserver.addOnPreDrawListener(alDibujar)
        onDispose { vista.viewTreeObserver.removeOnPreDrawListener(alDibujar) }
    }
    return WindowInsets.ime.union(WindowInsets(0, 0, 0, alto))
}

/** Solo el teclado, dentro de un modal. */
@Composable
fun Modifier.librarTeclado(): Modifier = windowInsetsPadding(teclado())

/** Libra las barras del teléfono y el teclado. */
@Composable
fun Modifier.librarBarras(): Modifier = librar(WindowInsets.safeDrawing.union(teclado()))

/** Solo los botones de abajo; el fondo sigue hasta el borde. */
@Composable
fun Modifier.librarBotones(): Modifier = librar(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))

/**
 * Diálogo para formularios. El de Material deja los botones detrás del teclado en pantallas pequeñas;
 * este se encoge para quedar siempre encima. Un contenido largo debe traer su propio desplazamiento.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DialogoApp(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
) {
    Dialog(onDismissRequest, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().librarBarras().padding(16.dp), contentAlignment = Alignment.Center) {
            Surface(
                Modifier.widthIn(max = 480.dp).fillMaxWidth(), shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Column(Modifier.padding(start = 22.dp, end = 22.dp, top = 20.dp, bottom = 10.dp)) {
                    ProvideTextStyle(MaterialTheme.typography.titleLarge) { title() }
                    Box(Modifier.weight(1f, fill = false).padding(top = 12.dp, bottom = 6.dp)) {
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium) { text() }
                    }
                    // Si los dos botones no caben en una línea, el principal baja
                    FlowRow(
                        Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    ) {
                        dismissButton?.invoke()
                        confirmButton()
                    }
                }
            }
        }
    }
}

/** El título [largo] si cabe en una línea; si no, el [corto]. */
@Composable
fun TituloBarra(largo: String, corto: String = largo) {
    val estilo = LocalTextStyle.current.copy(fontSize = 17.sp)
    val medidor = rememberTextMeasurer()
    BoxWithConstraints {
        val cabe = medidor.measure(largo, estilo, softWrap = false, maxLines = 1).size.width <= constraints.maxWidth
        Text(if (cabe) largo else corto, style = estilo, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun Fila(etiqueta: String, valor: String, destacado: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(
            etiqueta, Modifier.weight(1f).padding(end = 8.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            valor,
            maxLines = 1,
            softWrap = false,
            style = if (destacado) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontFamily = Bricolage,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun CampoMonto(valor: String, alCambiar: (String) -> Unit, etiqueta: String = "Monto (RD$)", modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = valor,
        onValueChange = { nuevo -> alCambiar(nuevo.filter { it.isDigit() || it == '.' || it == ',' }) },
        label = { Text(etiqueta) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier.fillMaxWidth(),
    )
}
