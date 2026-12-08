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


def es_duplicado(nuevo: Candidato, existente: Candidato) -> bool:
    if nuevo.id == existente.id:
        return False
    if nuevo.fuente == existente.fuente and nuevo.fuente != "paypal_notif":
        # Dos correos del mismo banco con igual monto y día son dos compras distintas.
        return False
    if nuevo.monto_centavos != existente.monto_centavos or nuevo.moneda != existente.moneda:
        return False
    if abs((nuevo.fecha - existente.fecha).days) > DIAS_TOLERANCIA:
        return False
    if comercios_parecidos(nuevo, existente):
        return True
    # Un pago de PayPal contra un consumo 'PAYPAL *...' del banco con el mismo monto exacto.
    fuentes_paypal = {"paypal_correo", "paypal_notif"}
    if nuevo.fuente in fuentes_paypal and es_paypal(existente.comercio):
        return True
    if existente.fuente in fuentes_paypal and es_paypal(nuevo.comercio):
        return True
    return False


def buscar_original(nuevo: Candidato, existentes: list[Candidato]) -> Candidato | None:
    for e in existentes:
        if es_duplicado(nuevo, e):
            return e
    return None
