# Arquitectura

## Piezas

### Servidor (`server/`)
- **FastAPI** con autenticación por token Bearer. El token se guarda como hash SHA-256 en la configuración.
- **SQLite** en modo WAL. Respaldos con `VACUUM INTO`.
- **Lector de Gmail**: tarea periódica (cada 5 minutos) con permiso `gmail.readonly`. Busca solo los remitentes conocidos.
- **Parsers** por fuente (`app/parsers/`): Banco Popular, recibos de PayPal y aviso de corte de la tarjeta.
- **Dominio** (`app/dominio/`): quincenas, categorización por reglas de comercio, detección de duplicados y resúmenes.

### App Android (`android/`)
- Kotlin, Jetpack Compose, Room como fuente de verdad local, WorkManager para sincronizar.
- `NotificationListenerService` para las notificaciones de PayPal.
- Notificaciones locales para alertas de tope y recordatorios (`AlarmManager`).

## Fuentes de datos

| Fuente | Remitente | Uso |
|---|---|---|
| Banco Popular | `notificaciones@popularenlinea.com`, asunto `Notificación de Consumo` | Monto, moneda, fecha, comercio, estatus. Solo cuenta `Aprobada`. |
| PayPal | `service@intl.paypal.com`, asunto `Recibo de su pago a ...` | Monto en DOP cobrado a la tarjeta. |
| Aviso de tarjeta | `popularteinforma@popularenlinea.com` | Balance del corte y fecha límite. |
| Notificación PayPal | App de PayPal en el celular | Igual que el recibo por correo. |

## Reglas

- **Duplicados**: dos registros son el mismo gasto si coinciden el monto, el día y el comercio (comparación aproximada), aunque vengan de fuentes distintas. Un consumo del banco `PAYPAL *X` y un recibo de PayPal a `X` cuentan una sola vez.
- **Tarjeta de crédito**: los consumos con la tarjeta no se suman como gasto; cuenta el **pago mensual** a la tarjeta.
- **Reembolsos**: se anotan a mano y restan del gasto de su categoría.
- **Quincenas**: alineadas con los cobros. Van del 15 al 29 y del 30 al 14 (en febrero, la segunda empieza el último día del mes). Los topes se reinician al empezar cada una.
- **Categorías**: cada comercio se compara con reglas (texto contenido en el nombre). Lo que no coincide va a "Otros" y la app pregunta la categoría; la respuesta se guarda como regla nueva.

## Sincronización

- Cada registro tiene un `id` UUID creado donde nace (servidor o celular), así que crear dos veces el mismo registro no lo duplica.
- El celular envía sus cambios pendientes y pide los cambios del servidor desde su última sincronización (`desde=<marca de tiempo>`).
- En conflicto: el servidor gana en los datos leídos del correo; el celular gana en ediciones manuales (categoría, notas, registros manuales).
- Los borrados son lógicos (`borrado = true`) para que se propaguen.
