"""Recibos de pago de PayPal (service@intl.paypal.com, 'Recibo de su pago a ...').

Se usa el monto en DOP cobrado a la tarjeta, que es el que aparece en el banco.
El descriptor ('PAYPAL *DEEPSEERWEA') se guarda como alias para unirlo con el consumo del banco.
"""

from __future__ import annotations

import re

from app.parsers.comun import (
    ErrorDeParser,
    Movimiento,
    a_centavos,
    a_texto,
    fecha_texto_es,
)

REMITENTE = "paypal.com"

_ASUNTO = re.compile(r"Recibo de su pago a\s+(?P<comercio>.+)", re.IGNORECASE)
_PAGADO = re.compile(r"Ha pagado\s+\$?(?P<monto>[\d,]+\.\d{2})\s+(?P<moneda>[A-Z]{3})\s+a\s+", re.IGNORECASE)
_ID = re.compile(r"Id\. de transacci[oó]n\s+\[?(?P<id>[A-Z0-9]{10,20})", re.IGNORECASE)
_FECHA = re.compile(r"Fecha de la transacci[oó]n\s+(?P<fecha>\d{1,2}\s+\w+\.?\s+\d{4})", re.IGNORECASE)
_DESCRIPTOR = re.compile(r"estado de cuenta[^\"“]*[\"“](?P<desc>[^\"”]+)[\"”]", re.IGNORECASE)
_DOP = re.compile(r"\$?(?P<monto>[\d,]+\.\d{2})\s*DOP", re.IGNORECASE)
_TARJETA = re.compile(r"(?P<tarjeta>(?:Visa|Mastercard|MasterCard|Amex)-\d{4})")


def es_recibo(remitente: str, asunto: str) -> bool:
    return REMITENTE in remitente.lower() and _ASUNTO.search(asunto) is not None


def parsear(asunto: str, cuerpo: str) -> Movimiento:
    # El descriptor viene entre comillas: se busca antes de quitar los asteriscos.
    crudo = a_texto(cuerpo.replace("*", "✱"))
    descriptor = _DESCRIPTOR.search(crudo)
    texto = a_texto(cuerpo)

    m_asunto = _ASUNTO.search(asunto)
    pagado = _PAGADO.search(texto)
    if not m_asunto or not pagado:
        raise ErrorDeParser("No parece un recibo de pago de PayPal")
    fecha = _FECHA.search(texto)
    if not fecha:
        raise ErrorDeParser("Falta la fecha de la transacción")
    id_tx = _ID.search(texto)
    dop = _DOP.search(texto)
    tarjeta = _TARJETA.search(texto)

    monto = a_centavos(pagado.group("monto"))
    moneda = pagado.group("moneda").upper()
    if dop:
        monto, moneda = a_centavos(dop.group("monto")), "DOP"

    return Movimiento(
        monto_centavos=monto,
        moneda=moneda,
        fecha=fecha_texto_es(fecha.group("fecha")),
        comercio=m_asunto.group("comercio").strip().rstrip(".").strip(),
        estatus="Aprobada",
        tarjeta=tarjeta.group("tarjeta") if tarjeta else "",
        alias=descriptor.group("desc").replace("✱", "*").strip() if descriptor else "",
        id_externo=f"paypal:{id_tx.group('id')}" if id_tx else "",
        extra={"monto_original": f"{pagado.group('monto')} {pagado.group('moneda').upper()}"},
    )
