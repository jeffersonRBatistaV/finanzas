"""Avisos de consumo del Banco Popular (notificaciones@popularenlinea.com).

Formatos vistos:
- Aprobada:  Monto | Moneda | Fecha | Comercio | Estatus   ('RD$503.30 Peso dominicano 01/12/2026 ...')
- Declinada: Monto | Fecha | Comercio | Estatus           ('US$20.00 30/11/2026 ... Declinada')
El asunto llega como 'Notificación de Consumo' o 'Notificacion de Consumo'.
"""

from __future__ import annotations

import re
from datetime import date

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


# Ingresos: 'Depósito por ATM' y 'Notificación transf recibida via app e IB'.
#   Monto | Fecha | Canal   ('RD 11,000.00 20261130 BANCO POPULAR OF.OLE ...' o 'RD 1,850.00 6/8/2026 APP POPULAR')
_FILA_INGRESO = re.compile(
    r"Canal\s+(?P<moneda>RD|US)\$?\s*(?P<monto>[\d,]+\.\d{2})\s+"
    r"(?P<fecha>\d{8}|\d{1,2}/\d{1,2}/\d{4})\s+(?P<canal>.+?)\s+(?:En caso|Si necesita|Para m[aá]s)",
    re.IGNORECASE,
)


def es_aviso_ingreso(remitente: str, asunto: str) -> bool:
    a = normalizar(asunto).lower()
    return REMITENTE in remitente.lower() and ("deposito" in a or "recibida" in a)


def parsear_ingreso(asunto: str, cuerpo: str) -> Movimiento:
    texto = a_texto(cuerpo)
    fila = _FILA_INGRESO.search(texto)
    if not fila:
        raise ErrorDeParser("No se encontró el detalle del ingreso")
    f = fila.group("fecha")
    fecha = date(int(f[:4]), int(f[4:6]), int(f[6:])) if "/" not in f else fecha_dmy(f)
    origen = "Depósito" if "deposito" in normalizar(asunto).lower() else "Transferencia recibida"
    return Movimiento(
        monto_centavos=a_centavos(fila.group("monto")),
        moneda="DOP" if fila.group("moneda").upper() == "RD" else "USD",
        fecha=fecha,
        comercio=f"{origen} · {fila.group('canal').strip()}",
        estatus="Aprobada",
        es_ingreso=True,
    )
