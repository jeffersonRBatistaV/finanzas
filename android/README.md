# App Android

Kotlin, Jetpack Compose, Room y WorkManager. Android 8.0 (API 26) o superior.

```
app/src/main/java/com/jeffersonbatista/finanzas/
  FinanzasApp.kt     contenedor de dependencias, canales, alarmas y sync periódica
  MainActivity.kt    navegación: Panel (con Análisis y Mascota), Movimientos, Anotar, Metas, Chat y Ajustes (arriba)
  data/              Room (local/), cliente HTTP (remote/), repositorio y preferencias
  dominio/           quincenas, límite diario, compromisos, cierre, consejos, duplicados, lector de PayPal
  notif/             alertas de tope, recordatorios, lector de notificaciones de PayPal
  sync/              trabajo de sincronización
  ui/                pantallas en Compose (ui/mascota/: dragón 3D con OpenGL ES 2)
app/src/main/assets/mascota/   modelos 3D (.drg) y sombreadores
arte/mascota/generar.py        genera los modelos con Blender 5.2:
```

```
blender -b --factory-startup --python arte/mascota/generar.py -- app/src/main/assets/mascota
```

## Cómo funciona

- **Sin conexión primero:** todo se guarda en el celular. Los cambios quedan como pendientes y se envían cuando el servidor responde (cada 15 minutos, al abrir la app y tras cada cambio).
- **Alertas:** al llegar al 80% del tope de una categoría llega un aviso. Pasado el 100%, cada gasto nuevo de esa categoría dispara una alerta **insistente** que suena hasta que la tocas.
- **Límite diario:** lo que entra menos ahorro, tarjeta y pagos fijos, repartido entre los días que faltan. Si te pasas, baja; si gastas menos, la diferencia se guarda y no lo sube.
- **Al abrir:** primero pregunta por el ahorro y los pagos, luego el cierre de la quincena y al final lo que pasó (cada alerta una sola vez).
- **Cierre de quincena:** los primeros 7 días pide mandar lo que sobró a la tarjeta o a tus metas.
- **Consejos:** salen de tus datos con reglas locales, sin IA.
- **Recordatorios:** días 15, 16, 20, 24, 30, último del mes y los de tus pagos fijos, con alarmas exactas que se reprograman al reiniciar el teléfono.
- **PayPal:** con el acceso a notificaciones activado, la app lee **solo** las notificaciones de la app de PayPal y anota el pago. Si después llega el mismo cargo del banco, se cuenta una vez. En *Ajustes → Conexión* se ven las últimas que leyó y si las entendió.

## Primera vez

1. Instala el APK (desde *Releases* o el artefacto `finanzas-apk` de la última compilación).
2. Acepta el permiso de notificaciones.
3. *Ajustes → Conexión:* la dirección (`https://finanzas.jeffersonbatista.lat`) y el token que dio `python -m app.herramientas token`.
4. *Ajustes → Ingresos y ahorro:* ingresos de cada cobro. Lo apartado se calcula con tus metas, la tarjeta y los pagos fijos.
5. *Ajustes → Permisos:* activa la lectura de notificaciones de PayPal y las alarmas exactas.

## Compilar

GitHub Actions compila en cada push a `android/` (pruebas unitarias + APK). Con un tag `v*` publica el APK como release. La firma sale de los secretos `FIRMA_BASE64`, `FIRMA_CLAVE` y `FIRMA_ALIAS`; sin ellos genera un APK de depuración.

En local, con Android SDK y Gradle 8.11:

```sh
gradle testDebugUnitTest assembleDebug
```
