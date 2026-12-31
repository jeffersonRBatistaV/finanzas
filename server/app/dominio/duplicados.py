"""Detección de un mismo gasto que llega por fuentes distintas.

Regla del plan: mismo monto, mismo día y comercio parecido. Se permite un día de
diferencia porque el banco y PayPal pueden fechar con zonas horarias distintas.
"""

from __future__ import annotations

from dataclasses import dataclass
from datetime import date
from difflib import SequenceMatcher

from app.dominio.texto import es_paypal, normalizar, sin_pasarela

SIMILITUD_MINIMA = 0.6
DIAS_TOLERANCIA = 1


@dataclass(frozen=True)
class Candidato:
    id: str
    monto_centavos: int
    moneda: str
    fecha: date
    comercio: str
    alias: str
    fuente: str


def _nombres(c: Candidato) -> list[str]:
    return [sin_pasarela(normalizar(n)) for n in (c.comercio, c.alias) if n.strip()]


def _parecidos(a: str, b: str) -> bool:
    if not a or not b:
        return False
    if a in b or b in a:
        return True
    # Los descriptores del banco cortan nombres ('DEEPSEERWEA' vs 'HANGZHOU DEEPSEEK AR'):
    # se compara también cada palabra larga contra el otro nombre.
    for palabra in a.split():
        if len(palabra) >= 5 and any(
            SequenceMatcher(None, palabra, otra).ratio() >= 0.75 for otra in b.split()
        ):
            return True
    return SequenceMatcher(None, a, b).ratio() >= SIMILITUD_MINIMA


def comercios_parecidos(a: Candidato, b: Candidato) -> bool:
    return any(_parecidos(x, y) for x in _nombres(a) for y in _nombres(b))


FUENTES_PAYPAL = {"paypal_correo", "paypal_notif"}
# Diferencia aceptada al comparar US$ con RD$: PayPal cobra comisión de conversión
# y la tasa configurada no es exacta.
TOLERANCIA_CAMBIO = 0.08
TASA_POR_DEFECTO = 62.0


def _relacion_paypal(a: Candidato, b: Candidato) -> bool:
    return (a.fuente in FUENTES_PAYPAL and es_paypal(b.comercio)) or (
        b.fuente in FUENTES_PAYPAL and es_paypal(a.comercio)
    )


def montos_equivalentes(a: Candidato, b: Candidato, tasa: float) -> bool:
    if a.moneda == b.moneda:
        return a.monto_centavos == b.monto_centavos
    usd, dop = (a, b) if a.moneda == "USD" else (b, a)
    if usd.moneda != "USD" or dop.moneda != "DOP" or dop.monto_centavos <= 0:
        return False
    estimado = usd.monto_centavos * tasa
    return abs(estimado - dop.monto_centavos) / dop.monto_centavos <= TOLERANCIA_CAMBIO


def es_duplicado(nuevo: Candidato, existente: Candidato, tasa: float = TASA_POR_DEFECTO) -> bool:
    if nuevo.id == existente.id:
        return False
    if nuevo.fuente == existente.fuente and nuevo.fuente != "paypal_notif":
        # Dos correos del mismo banco con igual monto y día son dos compras distintas.
        return False
    if abs((nuevo.fecha - existente.fecha).days) > DIAS_TOLERANCIA:
        return False
    if nuevo.moneda != existente.moneda:
        # Solo se cruzan monedas en pagos de PayPal (notificación en US$, banco en RD$).
        if not (_relacion_paypal(nuevo, existente) or (
            nuevo.fuente in FUENTES_PAYPAL and existente.fuente in FUENTES_PAYPAL
        )):
            return False
        return montos_equivalentes(nuevo, existente, tasa) and (
            _relacion_paypal(nuevo, existente) or comercios_parecidos(nuevo, existente)
        )
    if nuevo.monto_centavos != existente.monto_centavos:
        return False
    if comercios_parecidos(nuevo, existente):
        return True
    # Un pago de PayPal contra un consumo 'PAYPAL *...' del banco con el mismo monto exacto.
    return _relacion_paypal(nuevo, existente)


def buscar_original(
    nuevo: Candidato, existentes: list[Candidato], tasa: float = TASA_POR_DEFECTO
) -> Candidato | None:
    for e in existentes:
        if es_duplicado(nuevo, e, tasa):
            return e
    return None


def prioridad(c: Candidato) -> int:
    """Qué registro debe quedar como original: el que trae el monto en pesos del banco."""
    orden = {"popular": 0, "paypal_correo": 1, "manual": 2, "paypal_notif": 3}
    return orden.get(c.fuente, 9) + (10 if c.moneda != "DOP" else 0)
