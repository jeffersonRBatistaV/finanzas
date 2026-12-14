package com.jeffersonbatista.finanzas.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.jeffersonbatista.finanzas.FinanzasApp
import com.jeffersonbatista.finanzas.MainActivity
import com.jeffersonbatista.finanzas.dominio.EstadoLimite
import com.jeffersonbatista.finanzas.dominio.Nivel
import com.jeffersonbatista.finanzas.dominio.pesos
import com.jeffersonbatista.finanzas.ui.tema.ColoresNivel
import com.jeffersonbatista.finanzas.ui.tema.EsquemaClaro
import com.jeffersonbatista.finanzas.ui.tema.Papel
import java.time.LocalDate

private data class FilaWidget(val nombre: String, val progreso: Float, val nivel: Nivel)

private data class DatosWidget(
    val disponible: Long,
    val limite: EstadoLimite,
    val hasta: LocalDate,
    val filas: List<FilaWidget>,
    val oculto: Boolean,
)

/** Widget de la pantalla de inicio: disponible, gasto por día y las categorías más cargadas. */
class WidgetFinanzas : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val datos = cargar(context)
        provideContent { GlanceTheme(androidx.glance.material3.ColorProviders(EsquemaClaro, EsquemaClaro)) { Contenido(datos) } }
    }

    private suspend fun cargar(context: Context): DatosWidget {
        val app = context.applicationContext as FinanzasApp
        val hoy = LocalDate.now()
        val f = app.repo.foto()
        val r = f.resumen(hoy)
        val filas = r.categorias.filter { it.categoria.topeCentavos != null && it.gastadoCentavos > 0 }
            .sortedByDescending { it.porcentaje ?: 0.0 }
            .take(3)
            .map { FilaWidget(it.categoria.nombre, ((it.porcentaje ?: 0.0) / 100).toFloat().coerceIn(0f, 1f), it.nivel) }
        return DatosWidget(r.disponible, f.limite(hoy), r.quincena.fin.plusDays(1), filas, app.prefs.ocultarMontos)
    }

    @Composable
    private fun Contenido(d: DatosWidget) {
        val texto = GlanceTheme.colors.onSurface
        val suave = GlanceTheme.colors.onSurfaceVariant
        fun monto(c: Long, compacto: Boolean = true) = if (d.oculto) "RD$•••" else pesos(c, compacto = compacto)
        Column(
            GlanceModifier.fillMaxSize().background(ColorProvider(Papel)).cornerRadius(20.dp)
                .padding(14.dp).clickable(actionStartActivity<MainActivity>()),
        ) {
            // Sin ingresos configurados no hay límite: se muestra lo disponible
            val grande = if (d.limite.activo) d.limite.quedaHoy else d.disponible
            Text(
                when {
                    !d.limite.activo -> "Disponible hasta el ${d.hasta.dayOfMonth}"
                    grande < 0L -> "Hoy te pasaste"
                    grande == 0L -> "Hoy no gastes"
                    else -> "Hoy puedes gastar"
                },
                style = TextStyle(color = suave, fontSize = 12.sp),
            )
            Text(
                monto(grande, compacto = false),
                style = TextStyle(
                    color = if (grande < 0L) ColorProvider(ColoresNivel.excedido) else texto,
                    fontSize = 24.sp, fontWeight = FontWeight.Bold,
                ),
            )
            if (d.limite.activo) {
                Text(
                    "${monto(d.disponible)} hasta el ${d.hasta.dayOfMonth}",
                    style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                )
            }
            d.filas.forEach { f ->
                Spacer(GlanceModifier.height(8.dp))
                Row(GlanceModifier.fillMaxWidth()) {
                    Text(f.nombre, style = TextStyle(color = texto, fontSize = 12.sp))
                }
                LinearProgressIndicator(
                    progress = f.progreso,
                    modifier = GlanceModifier.fillMaxWidth().height(6.dp),
                    color = ColorProvider(
                        when (f.nivel) {
                            Nivel.OK -> ColoresNivel.ok
                            Nivel.AVISO -> ColoresNivel.aviso
                            Nivel.EXCEDIDO -> ColoresNivel.excedido
                        },
                    ),
                    backgroundColor = GlanceTheme.colors.surfaceVariant,
                )
            }
        }
    }

    companion object {
        /** Redibuja los widgets puestos; se llama tras sincronizar o anotar. */
        suspend fun actualizar(context: Context) {
            try {
                WidgetFinanzas().updateAll(context)
            } catch (_: Exception) {
                // Sin widgets puestos o el sistema no está listo: no importa.
            }
        }
    }
}

class ReceptorWidget : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WidgetFinanzas()
}
