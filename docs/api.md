# API

Todas las rutas, menos `/salud`, piden `Authorization: Bearer <token>`. Los montos van en **centavos** (enteros) al escribir; el resumen los devuelve en pesos. La documentación interactiva está en `/docs` del servidor.

| Método | Ruta | Uso |
|---|---|---|
| GET | `/salud` | Estado y versión |
| GET | `/resumen?fecha=AAAA-MM-DD` | Panel: disponible, categorías con nivel de tope, tarjeta, ahorro, próximos pagos |
| GET | `/transacciones?desde=&hasta=&categoria_id=` | Listado (sin duplicados por defecto) |
| POST | `/transacciones` | Gasto, reembolso o pago a la tarjeta (manual o de la notificación de PayPal) |
| PATCH | `/transacciones/{id}` | Cambiar categoría (aprende la regla), nota o borrar |
| GET/POST | `/categorias` | Listar o crear categorías |
| PUT | `/categorias/{id}` | Cambiar nombre, tope u orden |
| GET/POST/DELETE | `/reglas` | Reglas de comercio → categoría |
| GET | `/config` · PUT `/config/{clave}` | Ingresos, apartados, metas y tasa US$ |
| GET/POST | `/ahorro` | Aportes al fondo de emergencia |
| GET | `/sync?desde=<ms>` | Cambios del servidor desde una marca de tiempo |
| POST | `/sync` | Cambios del celular (`{"cambios": {"tabla": [filas]}}`) |
| GET | `/ia` | Uso de la IA: llamadas del lector y mensajes del chat de hoy, tokens del mes |
| POST | `/ia/chat` | Chat de la app: reenvía `{"mensajes", "herramientas", "nuevo"}` a la IA y devuelve `{"mensaje", "restantes"}`. Las herramientas las ejecuta el celular. Tope propio de mensajes al día (`FINANZAS_IA_CHAT_MENSAJES_DIA`, 50) |

## Niveles de tope

| Nivel | Condición |
|---|---|
| `ok` | Menos del 80% del tope, o sin tope |
| `aviso` | Del 80% al 100% |
| `excedido` | Más del 100%: la app alerta en cada gasto nuevo de la categoría |

## Disponible

`disponible = ingreso del cobro − apartado del cobro − gasto de la quincena`

El cobro del día 15 financia la quincena del 15 al 29; el del día 30, la del 30 al 14. Los apartados (tarjeta, ahorro, internet) se configuran en `/config`.

## Ejemplo

```sh
curl -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"tipo":"reembolso","monto_centavos":1200000,"fecha":"2026-12-10","comercio":"Viamar","categoria_id":"vehiculo"}' \
  https://finanzas.jeffersonbatista.lat/transacciones
```
