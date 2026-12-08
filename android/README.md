# App Android

Kotlin, Jetpack Compose, Room y WorkManager. Android 8.0 (API 26) o superior.

```
app/src/main/java/com/jeffersonbatista/finanzas/
  FinanzasApp.kt     contenedor de dependencias, canales, alarmas y sync periódica
  MainActivity.kt    navegación: Panel, Movimientos, Tarjeta y ahorro, Ajustes
  data/              Room (local/), cliente HTTP (remote/), repositorio y preferencias
  dominio/           quincenas, categorías, duplicados, resumen, lector de texto de PayPal
  notif/             alertas de tope, recordatorios, lector de notificaciones de PayPal
  sync/              trabajo de sincronización
  ui/                pantallas en Compose
```

## Cómo funciona

- **Sin conexión primero:** todo se guarda en el celular. Los cambios quedan como pendientes y se envían cuando el servidor responde (cada 15 minutos, al abrir la app y tras cada cambio).
- **Alertas:** al llegar al 80% del tope de una categoría llega un aviso. Pasado el 100%, cada gasto nuevo de esa categoría dispara una alerta **insistente** que suena hasta que la tocas.
- **Recordatorios:** días 4, 15, 16, 20, 24, 30 y último del mes, con alarmas exactas que se reprograman al reiniciar el teléfono.
- **PayPal:** con el acceso a notificaciones activado, la app lee **solo** las notificaciones de la app de PayPal y anota el pago. Si después llega el mismo cargo del banco, se cuenta una vez. En *Ajustes → Notificaciones de PayPal recientes* se ven las últimas que leyó, marcadas ✓ si las entendió.

## Primera vez

1. Instala el APK (desde *Releases* o el artefacto `finanzas-apk` de la última compilación).
2. Acepta el permiso de notificaciones.
3. *Ajustes → Servidor:* la dirección (`https://finanzas.jeffersonbatista.lat`) y el token que dio `python -m app.herramientas token`.
4. *Ajustes → Presupuesto:* ingresos y apartados de cada cobro.
5. *Ajustes → Permisos:* activa la lectura de notificaciones de PayPal y las alarmas exactas.

## Compilar

GitHub Actions compila en cada push a `android/` (pruebas unitarias + APK). Con un tag `v*` publica el APK como release. La firma sale de los secretos `FIRMA_BASE64`, `FIRMA_CLAVE` y `FIRMA_ALIAS`; sin ellos genera un APK de depuración.

En local, con Android SDK y Gradle 8.11:

```sh
gradle testDebugUnitTest assembleDebug
```
