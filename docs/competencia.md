# Análisis de la competencia

Comparación con las apps de presupuesto premium más usadas (2026) para decidir qué le falta a Finanzas.

| | YNAB | Monarch | Copilot | Wallet / Spendee | **Finanzas** |
|---|---|---|---|---|---|
| Precio | US$14.99/mes | US$14.99/mes | US$13/mes, solo iOS (web en Android) | freemium | gratis, propia |
| Importación automática | Bancos de EE. UU. (Plaid) | Plaid, MX | Plaid | Salt Edge, pocos bancos de RD | **Correos del Popular + PayPal** (funciona en RD) |
| Presupuesto | Base cero, cada peso asignado | Por categoría / flexible | Por categoría, aprende | Por categoría | **Por quincena, alineado al cobro** |
| Ritmo de gasto | — | Sí | Gráfico real vs ideal | — | **Sí: por día y proyección** |
| Recurrentes / suscripciones | Programadas a mano | Detecta | Detecta, avisa subidas | Manual | **Detecta automáticamente** |
| Gráficos | Informes | Muchos | Muchos | Muchos | **Dona, barras, ritmo, comparación** |
| Categoría que aprende | Reglas | Reglas | IA que aprende | Reglas | **Aprende al corregir** |
| Alertas de tope | — | Sí | Sí | Sí | **80 % y alerta insistente al pasarse** |
| Plan de deuda (tarjeta) | Sí | Parcial | — | — | **Sí, simulador de pago e intereses** |
| Límite de gasto diario | — | Parcial | Parcial | — | **Sí, descuenta ahorro y pagos** |
| Cierre del período | Parcial | — | — | — | **Sí, manda el sobrante a la tarjeta** |
| Fondo de ahorro / metas | Sí | Sí | Sí | Sí | **Sí, varias metas, con confirmación en cada cobro** |
| Dividir un gasto en categorías | Sí | Sí | Sí | Parcial | **Sí** |
| Ingresos fuera del salario | Sí | Sí | Sí | Sí | **Sí, leídos del banco o anotados** |
| IA para clasificar | — | Parcial | Sí | — | **Sí, de respaldo y con tope diario** |
| Recordatorios al abrir | Parcial | Parcial | — | Parcial | **Sí, modal una vez por día** |
| Widget de pantalla de inicio | Sí | Sí | Sí | Sí | **Sí** |
| Bloqueo con huella | Sí | Sí | Face ID | Sí | **Sí** |
| Exportar CSV | Sí | Sí | Sí | Sí | **Sí** |
| Búsqueda en el historial | Sí | Sí | Sí | Sí | **Sí** |
| Modo privado (ocultar montos) | — | — | Sí | — | **Sí** |
| Sin conexión | Parcial | No | No | Parcial | **Sí, todo local primero** |
| Privacidad | Datos en su nube | Su nube | Su nube | Su nube | **Tu servidor, solo lectura de Gmail** |

## Qué nos diferencia

- Funciona con bancos dominicanos: ninguna de las grandes lee el Banco Popular.
- Quincenas reales (15 y 30), no meses: el presupuesto coincide con cuándo entra el dinero.
- Los datos viven en tu VPS y en tu teléfono, no en la nube de un tercero.

## Ideas que copiamos y cómo

1. **Ritmo de gasto (Copilot)**: línea real contra ideal y "puedes gastar X por día".
2. **Recurrentes (Copilot, Monarch)**: mismo comercio y monto parecido en meses distintos, 20–40 días entre cobros.
3. **Consejos (Copilot Intelligence)**: frases cortas según tus datos, sin IA en la nube: ritmo, hábitos, topes, suscripciones, tarjeta y metas.
4. **Widget, bloqueo, exportar, buscar, modo privado**: lo básico que toda app premium tiene.

## Hecho para usarla sin tocar nada

- El ahorro y los pagos fijos se apartan solos (tú confirmas cuando los haces); el balance de la tarjeta sale del aviso del banco.
- Más de 120 patrones de comercios de RD y recategorización automática de lo que queda en Otros.
- Resúmenes por notificación al cerrar cada quincena y cada domingo.
- Aviso cuando una suscripción sube de precio.
- Deshacer y papelera para lo borrado por error.

## Dónde estamos frente a las premium (evaluación honesta)

**A la par o mejor** en lo que importa para un uso personal diario: captura automática sin tocar nada, presupuesto por quincena, ritmo y proyección que descuentan lo apartado, topes con alertas, recurrentes con aviso de subidas, metas, división de gastos, deuda de la tarjeta, widget, huella, modo privado, exportar, buscar, deshacer, y funciona sin conexión. Además lee el Banco Popular, que ninguna de las grandes lee.

**Todavía por debajo** y sin planes cercanos:

- **Probada en teléfono real:** solo se ha probado en un emulador de CI (instalación limpia, actualización sobre la versión anterior, capturas y cierres inesperados). Falta uso real durante varias quincenas.
- **Otras cuentas del banco** (ahorros, préstamos) y patrimonio neto: solo se sigue la tarjeta y las metas.
- **Varios usuarios** o presupuesto compartido, etiquetas, adjuntar recibos: no existen.
- **Solo Android** y un solo banco principal más PayPal: otro banco exige un parser nuevo.

Conclusión: en funciones de uso diario está al nivel de las premium; en madurez (pruebas en dispositivos reales, otros bancos) todavía no.

Fuentes: [NerdWallet, mejores apps de presupuesto 2026](https://www.nerdwallet.com/finance/learn/best-budget-apps), [Engadget](https://www.engadget.com/best-budgeting-apps-120036303.html), [Copilot en la App Store](https://apps.apple.com/us/app/id1447330651), [Panel de Copilot](https://intercom.help/copilotmoney/en/articles/6045480-dashboard-tab-overview), [The Penny Hoarder, reseña de Copilot](https://www.thepennyhoarder.com/budgeting/budgeting-copilot-money-review/).
