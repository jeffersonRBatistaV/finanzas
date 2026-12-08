# Finanzas

App personal de finanzas para Android, con un servidor propio que lee los avisos de consumo del correo y los clasifica por categoría.

- **Gastos por categoría** con topes por quincena, que se reinician con cada cobro (días 15 y 30).
- **Alertas** al llegar al 80% de un tope y en cada gasto nuevo después de pasarlo.
- **Plan de la tarjeta de crédito**: balance del corte, pago mensual y meses para liquidarla.
- **Meta de ahorro** con progreso y fecha estimada.
- **Recordatorios** de pagos y cobros.
- **Funciona sin conexión**: el celular guarda todo y sincroniza cuando el servidor responde.

## Cómo está armado

```
Gmail (avisos del banco y PayPal)
      │  Gmail API, solo lectura
      ▼
Servidor (Python + FastAPI + SQLite)  ──HTTPS + token──▶  App Android (Kotlin + Compose + Room)
                                                              ▲
                                       Notificaciones de PayPal en el celular
```

| Carpeta | Contenido |
|---|---|
| [`server/`](server/) | API, lector de Gmail, parsers y reglas de categorías |
| [`android/`](android/) | App Android |
| [`docs/`](docs/) | Arquitectura, API y despliegue |

## Empezar

- Servidor en local: ver [`server/README.md`](server/README.md).
- Despliegue en un VPS: ver [`docs/despliegue.md`](docs/despliegue.md).
- APK: se compila en GitHub Actions y se publica en *Releases* al crear un tag `v*`.

## Seguridad

Ninguna credencial, token, base de datos ni archivo `.env` se sube aquí, aunque el repositorio sea privado: los secretos viven en variables de entorno del servidor y en GitHub Secrets.

## Uso

Proyecto personal, de uso exclusivo de su autor. Todos los derechos reservados.
