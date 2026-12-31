"""Cálculos del panel: gasto por categoría, disponible, tarjeta, ahorro y próximos pagos."""

from __future__ import annotations

import calendar
import json
import math
import sqlite3
from dataclasses import asdict, dataclass, field
from datetime import date, timedelta

from app.db import leer_config
from app.dominio.quincena import Quincena, quincena_de

UMBRAL_AVISO = 0.8
# El corte suele caer unos 20 días antes de la fecha límite: los consumos desde entonces se suman.
DIAS_CORTE_A_LIMITE = 20
# El aviso del banco llega unos 3 días antes del límite y ya descuenta los pagos hechos hasta entonces.
DIAS_AVISO_A_LIMITE = 3
# Los consumos con tarjeta de crédito cuentan como gasto desde esta fecha (igual que en la app).
CREDITO_CUENTA_DESDE = "2026-12-28"
ES_GASTO = f"(tipo = 'gasto' OR (tipo = 'consumo_credito' AND fecha >= '{CREDITO_CUENTA_DESDE}'))"


@dataclass
class Pago:
    dia: int | str  # número de día o 'ultimo'
    concepto: str
    monto: float | None = None


PAGOS_FIJOS = [
    Pago(4, "Pagar internet", 1500),
    Pago(15, "Cobro: separar tarjeta y ahorro"),
    Pago(16, "Confirmar ahorro"),
    Pago(20, "Preparar pago de la tarjeta"),
    Pago(24, "Fecha límite de la tarjeta"),
    Pago(30, "Cobro: separar gastos y revisar"),
    Pago("ultimo", "Revisión mensual de gastos"),
]


def _pesos(centavos: int) -> float:
    return round(centavos / 100, 2)


def _centavos_dop(monto: int, moneda: str, tasa: float) -> int:
    return round(monto * tasa) if moneda == "USD" else monto


@dataclass
class EstadoCategoria:
    id: str
    nombre: str
    gastado: float
    tope: float | None
    porcentaje: float | None
    nivel: str  # 'ok', 'aviso' (>= 80 %) o 'excedido' (> 100 %)


def nivel_de(gastado_c: int, tope_c: int | None) -> tuple[float | None, str]:
    if not tope_c:
        return None, "ok"
    p = gastado_c / tope_c
    if p > 1:
        return round(p * 100, 1), "excedido"
    if p >= UMBRAL_AVISO:
        return round(p * 100, 1), "aviso"
    return round(p * 100, 1), "ok"


def repartir(categoria_id: str | None, monto: int, partes: str) -> list[tuple[str, int]]:
    """Reparte un monto entre la categoría principal y las partes de una división.
    Si las partes no son válidas o suman más que el total, todo queda en la principal."""
    principal = categoria_id or "otros"
    if not partes:
        return [(principal, monto)]
    try:
        lista = [(str(p["categoria_id"]), int(p["monto_centavos"])) for p in json.loads(partes)]
    except (ValueError, TypeError, KeyError):
        return [(principal, monto)]
    asignado = sum(m for _, m in lista)
    if any(m <= 0 for _, m in lista) or asignado > monto:
        return [(principal, monto)]
    resto = monto - asignado
    return ([(principal, resto)] if resto else []) + lista


def gasto_por_categoria(con: sqlite3.Connection, q: Quincena, tasa: float) -> dict[str, int]:
    filas = con.execute(
        "SELECT categoria_id, tipo, monto_centavos, moneda, partes FROM transacciones "
        f"WHERE borrado = 0 AND duplicado_de IS NULL AND (tipo = 'reembolso' OR {ES_GASTO}) "
        "AND fecha BETWEEN ? AND ?",
        (q.inicio.isoformat(), q.fin.isoformat()),
    ).fetchall()
    totales: dict[str, int] = {}
    for f in filas:
        signo = -1 if f["tipo"] == "reembolso" else 1
        for cid, monto in repartir(f["categoria_id"], f["monto_centavos"], f["partes"]):
            totales[cid] = totales.get(cid, 0) + signo * _centavos_dop(monto, f["moneda"], tasa)
    return totales


def estado_categorias(con: sqlite3.Connection, q: Quincena) -> list[EstadoCategoria]:
    tasa = float(leer_config(con)["tasa_usd_dop"])
    totales = gasto_por_categoria(con, q, tasa)
    salida = []
    for c in con.execute(
        "SELECT id, nombre, tope_centavos FROM categorias WHERE borrado = 0 ORDER BY orden, nombre"
    ):
        gastado = max(totales.get(c["id"], 0), 0)
        porcentaje, nivel = nivel_de(gastado, c["tope_centavos"])
        salida.append(EstadoCategoria(
            c["id"], c["nombre"], _pesos(gastado),
            _pesos(c["tope_centavos"]) if c["tope_centavos"] is not None else None,
            porcentaje, nivel,
        ))
    return salida


@dataclass
class EstadoTarjeta:
    balance_corte: float | None
    fecha_limite: str | None
    pagado_desde_corte: float
    balance_estimado: float | None
    pago_mensual: float
    meses_restantes: int | None
    consumido_desde_corte: float = 0
    ajustado: str | None = None  # día en que se escribió el balance del banco en la app


def _balance_ajustado(conf: dict[str, str]) -> dict | None:
    """Balance escrito en la app: {"monto_centavos", "fecha", "incluidos"}."""
    try:
        b = json.loads(conf.get("balance_tarjeta") or "")
        return {"monto": int(b["monto_centavos"]), "fecha": date.fromisoformat(b["fecha"]).isoformat(),
                "incluidos": set(b.get("incluidos") or [])}
    except (ValueError, TypeError, KeyError):
        return None


def estado_tarjeta(con: sqlite3.Connection, conf: dict[str, str]) -> EstadoTarjeta:
    pago_mensual = float(conf["pago_tarjeta_mensual"])
    corte = con.execute(
        "SELECT balance_centavos, fecha_limite FROM cortes_tarjeta WHERE borrado = 0 "
        "ORDER BY fecha_limite DESC LIMIT 1"
    ).fetchone()
    ajuste = _balance_ajustado(conf)
    if corte is None and ajuste is None:
        return EstadoTarjeta(None, None, 0, None, pago_mensual, None)
    limite = date.fromisoformat(corte["fecha_limite"]) if corte else None
    tasa = float(conf["tasa_usd_dop"])

    def suma(tipo: str, dias: int) -> int:
        desde = ajuste["fecha"] if ajuste else (limite - timedelta(days=dias)).isoformat()
        filas = con.execute(
            "SELECT id, fecha, monto_centavos, moneda FROM transacciones "
            "WHERE borrado = 0 AND tipo = ? AND fecha >= ?", (tipo, desde),
        ).fetchall()
        return sum(
            _centavos_dop(f["monto_centavos"], f["moneda"], tasa) for f in filas
            if not (ajuste and f["fecha"] == ajuste["fecha"] and f["id"] in ajuste["incluidos"])
        )

    base = ajuste["monto"] if ajuste else corte["balance_centavos"]
    pagado = suma("pago_tarjeta", DIAS_AVISO_A_LIMITE)
    consumido = suma("consumo_credito", DIAS_CORTE_A_LIMITE)
    balance = max(base + consumido - pagado, 0)
    meses = math.ceil(balance / 100 / pago_mensual) if pago_mensual > 0 else None
    return EstadoTarjeta(
        _pesos(base), limite.isoformat() if limite else None, _pesos(pagado),
        _pesos(balance), pago_mensual, meses, _pesos(consumido), ajuste["fecha"] if ajuste else None,
    )


@dataclass
class EstadoAhorro:
    ahorrado: float
    meta: float
    aporte_mensual: float
    porcentaje: float
    meses_restantes: int | None
    fecha_estimada: str | None


def _sumar_meses(d: date, meses: int) -> date:
    m = d.month - 1 + meses
    anio, mes = d.year + m // 12, m % 12 + 1
    return date(anio, mes, min(d.day, calendar.monthrange(anio, mes)[1]))


def estado_ahorro(con: sqlite3.Connection, conf: dict[str, str], hoy: date) -> EstadoAhorro:
    meta = float(conf["meta_ahorro"])
    aporte = float(conf["aporte_ahorro_mensual"])
    ahorrado = con.execute(
        "SELECT COALESCE(SUM(monto_centavos), 0) FROM aportes_ahorro WHERE borrado = 0 AND meta_id = 'emergencia'"
    ).fetchone()[0] / 100
    falta = max(meta - ahorrado, 0)
    meses = math.ceil(falta / aporte) if aporte > 0 else None
    fecha = _sumar_meses(hoy, meses).isoformat() if meses is not None else None
    porcentaje = round(min(ahorrado / meta, 1) * 100, 1) if meta > 0 else 100.0
    return EstadoAhorro(round(ahorrado, 2), meta, aporte, porcentaje, meses, fecha)


def proximos_pagos(hoy: date, cantidad: int = 4) -> list[dict]:
    salida: list[dict] = []
    d = hoy
    while len(salida) < cantidad and (d - hoy).days < 62:
        ultimo = calendar.monthrange(d.year, d.month)[1]
        for p in PAGOS_FIJOS:
            dia = ultimo if p.dia == "ultimo" else min(int(p.dia), ultimo)
            if dia == d.day:
                salida.append({"fecha": d.isoformat(), "concepto": p.concepto, "monto": p.monto})
        d += timedelta(days=1)
    return salida[:cantidad]


@dataclass
class Resumen:
    hoy: str
    quincena_inicio: str
    quincena_fin: str
    proximo_cobro: str
    ingreso_quincena: float
    apartado_quincena: float
    gastado_quincena: float
    ingresos_extra: float
    disponible: float
    categorias: list[EstadoCategoria] = field(default_factory=list)
    tarjeta: EstadoTarjeta | None = None
    ahorro: EstadoAhorro | None = None
    proximos_pagos: list[dict] = field(default_factory=list)
    sin_categoria: int = 0

    def a_dict(self) -> dict:
        return asdict(self)


def resumen(con: sqlite3.Connection, hoy: date) -> Resumen:
    conf = leer_config(con)
    q = quincena_de(hoy)
    cats = estado_categorias(con, q)
    gastado = round(sum(c.gastado for c in cats), 2)
    ingreso = float(conf[f"ingreso_quincena_{q.dia_cobro}"])
    apartado = float(conf[f"apartado_quincena_{q.dia_cobro}"])
    extra_c = con.execute(
        "SELECT COALESCE(SUM(monto_centavos), 0) FROM transacciones WHERE borrado = 0 AND tipo = 'ingreso' "
        "AND moneda = 'DOP' AND fecha BETWEEN ? AND ?",
        (q.inicio.isoformat(), q.fin.isoformat()),
    ).fetchone()[0]
    extra = round(extra_c / 100, 2)
    sin_categoria = con.execute(
        "SELECT COUNT(*) FROM transacciones WHERE borrado = 0 AND duplicado_de IS NULL "
        f"AND {ES_GASTO} AND categoria_id = 'otros' AND categoria_manual = 0 "
        "AND fecha BETWEEN ? AND ?",
        (q.inicio.isoformat(), q.fin.isoformat()),
    ).fetchone()[0]
    return Resumen(
        hoy=hoy.isoformat(),
        quincena_inicio=q.inicio.isoformat(),
        quincena_fin=q.fin.isoformat(),
        proximo_cobro=(q.fin + timedelta(days=1)).isoformat(),
        ingreso_quincena=ingreso,
        apartado_quincena=apartado,
        gastado_quincena=gastado,
        ingresos_extra=extra,
        disponible=round(ingreso + extra - apartado - gastado, 2),
        categorias=cats,
        tarjeta=estado_tarjeta(con, conf),
        ahorro=estado_ahorro(con, conf, hoy),
        proximos_pagos=proximos_pagos(hoy),
        sin_categoria=sin_categoria,
    )
