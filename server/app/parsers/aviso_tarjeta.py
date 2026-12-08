"""Aviso de fecha límite de la tarjeta de crédito (popularteinforma@popularenlinea.com).

Ejemplo: '... balance pendiente de tu último corte de RD$62,690.35 antes del día 24/11/2026 ...'
"""

from __future__ import annotations

import re

from app.parsers.comun import CorteTarjeta, ErrorDeParser, a_centavos, a_texto, fecha_dmy

REMITENTE = "popularteinforma@popularenlinea.com"

_BALANCE = re.compile(
    r"balance pendiente de tu [uú]ltimo corte de\s*RD\$\s*(?P<monto>[\d,]+\.\d{2})", re.IGNORECASE
)
_LIMITE = re.compile(r"antes del d[ií]a\s*(?P<fecha>\d{2}/\d{2}/\d{4})", re.IGNORECASE)
_TARJETA = re.compile(r"tu tarjeta\s+(?P<tipo>.+?)\s+terminada en\s+[\d\s-]*?(?P<ult>\d{4})\b", re.IGNORECASE)


def es_aviso(remitente: str, asunto: str) -> bool:
    return REMITENTE in remitente.lower() and "fecha l" in asunto.lower()


def parsear(cuerpo: str) -> CorteTarjeta:
    texto = a_texto(cuerpo)
    balance = _BALANCE.search(texto)
    limite = _LIMITE.search(texto)
    if not balance or not limite:
        raise ErrorDeParser("Falta el balance o la fecha límite")
    tarjeta = _TARJETA.search(texto)
    return CorteTarjeta(
        balance_centavos=a_centavos(balance.group("monto")),
        fecha_limite=fecha_dmy(limite.group("fecha")),
        tarjeta=f"{tarjeta.group('tipo').strip()} {tarjeta.group('ult')}" if tarjeta else "",
    )
