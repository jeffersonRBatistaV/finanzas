"""Avisos de consumo del Banco Popular (notificaciones@popularenlinea.com).

Formatos vistos:
- Aprobada:  Monto | Moneda | Fecha | Comercio | Estatus   ('RD$503.30 Peso dominicano 01/12/2026 ...')
- Declinada: Monto | Fecha | Comercio | Estatus           ('US$20.00 30/11/2026 ... Declinada')
El asunto llega como 'Notificación de Consumo' o 'Notificacion de Consumo'.
"""

from __future__ import annotations

import re

from app.dominio.texto import normalizar
from app.parsers.comun import ErrorDeParser, Movimiento, a_centavos, a_texto, fecha_dmy

REMITENTE = "notificaciones@popularenlinea.com"

_ESTATUS = r"Aprobada|Declinada|Rechazada|Reversada|Pendiente|Tarjeta con estatus"

_TARJETA = re.compile(
    r"utilizar su\s+(?:Tarjeta\s+)?(?P<tipo>[^,]*?)\s*,\s*terminada en\s+(?P<ult>\d{4})", re.IGNORECASE
)
_FILA = re.compile(
    r"(?P<moneda>RD|US)\$\s?(?P<monto>[\d,]+\.\d{2})\s+"
    r"(?:(?:Peso dominicano|D[oó]lar(?:es)?(?: estadounidense)?)\s+)?"
    r"(?P<fecha>\d{2}/\d{2}/\d{4})\s+"
    r"(?P<comercio>.+?)\s+"
    rf"(?P<estatus>{_ESTATUS})\b",
    re.IGNORECASE,
)


def es_aviso_consumo(remitente: str, asunto: str) -> bool:
    return REMITENTE in remitente.lower() and "consumo" in normalizar(asunto).lower()


def parsear(cuerpo: str) -> Movimiento:
    texto = a_texto(cuerpo)
    fila = _FILA.search(texto)
    if not fila:
        raise ErrorDeParser("No se encontró la fila de la transacción")
    tarjeta = _TARJETA.search(texto)
    tipo = tarjeta.group("tipo").strip() if tarjeta else ""
    ultimos = tarjeta.group("ult") if tarjeta else ""
    tipo_norm = normalizar(tipo)
    return Movimiento(
        monto_centavos=a_centavos(fila.group("monto")),
        moneda="DOP" if fila.group("moneda").upper() == "RD" else "USD",
        fecha=fecha_dmy(fila.group("fecha")),
        comercio=fila.group("comercio").strip(),
        estatus=fila.group("estatus").strip().capitalize(),
        tarjeta=f"{tipo} {ultimos}".strip(),
        # Solo se descartan como gasto los consumos con tarjeta de crédito explícita.
        es_credito="CREDITO" in tipo_norm or tipo_norm.startswith(("MC ", "MASTERCARD")),
    )
