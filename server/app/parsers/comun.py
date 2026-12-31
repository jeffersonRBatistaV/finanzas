"""Utilidades compartidas por los parsers de correo."""

from __future__ import annotations

import re
from dataclasses import dataclass, field
from datetime import date

from bs4 import BeautifulSoup

_ESPACIOS = re.compile(r"\s+")
# Guiones suaves y caracteres invisibles que los bancos meten en los correos
_INVISIBLES = dict.fromkeys(map(ord, "­\u200b‌‍﻿"), None)


class ErrorDeParser(ValueError):
    """El correo parece de la fuente correcta pero no tiene el formato esperado."""


@dataclass
class Movimiento:
    """Resultado de leer un aviso de consumo o pago."""

    monto_centavos: int
    moneda: str  # 'DOP' o 'USD'
    fecha: date
    comercio: str
    estatus: str
    tarjeta: str = ""          # p. ej. 'VISA DEBITO CLASICA 0000'
    es_credito: bool = False
    es_ingreso: bool = False   # dinero que entra (depósito, transferencia recibida)
    alias: str = ""            # descriptor alterno del comercio
    monto_dop_centavos: int | None = None  # equivalente en pesos, si el correo lo trae
    id_externo: str = ""
    extra: dict[str, str] = field(default_factory=dict)

    @property
    def aprobada(self) -> bool:
        return self.estatus.lower().startswith("aprobad") or self.estatus.lower() == "completado"


@dataclass
class CorteTarjeta:
    balance_centavos: int
    fecha_limite: date
    tarjeta: str


def a_texto(html_o_texto: str) -> str:
    """Convierte HTML (o texto) en una sola línea con espacios simples."""
    if "<" in html_o_texto and re.search(r"<(html|table|td|p|div|br)\b", html_o_texto, re.IGNORECASE):
        texto = BeautifulSoup(html_o_texto, "html.parser").get_text(" ")
    else:
        texto = html_o_texto
    texto = texto.translate(_INVISIBLES).replace("*", " ")
    return _ESPACIOS.sub(" ", texto).strip()


def a_centavos(monto: str) -> int:
    """'1,234.56' -> 123456."""
    limpio = monto.replace(",", "").strip()
    if not re.fullmatch(r"\d+(\.\d{1,2})?", limpio):
        raise ErrorDeParser(f"Monto no válido: {monto!r}")
    entero, _, dec = limpio.partition(".")
    return int(entero) * 100 + int((dec + "00")[:2])


def fecha_dmy(texto: str) -> date:
    d, m, a = (int(x) for x in texto.split("/"))
    return date(a, m, d)


MESES = {
    "ene": 1, "feb": 2, "mar": 3, "abr": 4, "may": 5, "jun": 6,
    "jul": 7, "ago": 8, "sep": 9, "sept": 9, "oct": 10, "nov": 11, "dic": 12,
}


def fecha_texto_es(texto: str) -> date:
    """'7 dic 2026' o '7 de diciembre de 2026' -> date."""
    m = re.search(r"(\d{1,2})\s+(?:de\s+)?([a-záéíóú]+)\.?\s+(?:de\s+)?(\d{4})", texto, re.IGNORECASE)
    if not m:
        raise ErrorDeParser(f"Fecha no válida: {texto!r}")
    mes = MESES.get(m.group(2).lower()[:4]) or MESES.get(m.group(2).lower()[:3])
    if not mes:
        raise ErrorDeParser(f"Mes no válido: {m.group(2)!r}")
    return date(int(m.group(3)), mes, int(m.group(1)))
