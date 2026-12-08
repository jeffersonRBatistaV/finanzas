"""Tareas que evitan trabajo manual. Corren con el lector de Gmail (cada 5 minutos)."""

from __future__ import annotations

import sqlite3
from datetime import date

from app.db import ahora_ms, leer_config, transaccion
from app.dominio.categorizar import CATEGORIA_POR_DEFECTO, cargar_reglas, categorizar


def recategorizar_otros(con: sqlite3.Connection) -> int:
    """Vuelve a clasificar los gastos que quedaron en 'otros' sin que tú los eligieras,
    por si una regla nueva (aprendida o añadida) ya los reconoce."""
    filas = con.execute(
        "SELECT id, comercio, alias FROM transacciones "
        "WHERE categoria_id = ? AND categoria_manual = 0 AND borrado = 0",
        (CATEGORIA_POR_DEFECTO,),
    ).fetchall()
    if not filas:
        return 0
    reglas = cargar_reglas(con)
    cambios = [(categorizar(f["comercio"], reglas, f["alias"]), f["id"]) for f in filas]
    cambios = [(c, i) for c, i in cambios if c != CATEGORIA_POR_DEFECTO]
    if cambios:
        t = ahora_ms()
        with transaccion(con):
            for cat, id_ in cambios:
                con.execute("UPDATE transacciones SET categoria_id = ?, actualizado = ? WHERE id = ?", (cat, t, id_))
    return len(cambios)


def aporte_automatico(con: sqlite3.Connection, hoy: date) -> bool:
    """Registra el aporte mensual al ahorro el día configurado, una vez por mes.

    Su id es 'auto-AAAA-MM': si lo borras, no se vuelve a crear ese mes.
    No aporta si la meta ya está cumplida.
    """
    cfg = leer_config(con)
    if cfg.get("ahorro_automatico", "0") != "1":
        return False
    try:
        dia = int(cfg.get("dia_aporte_ahorro", "15"))
        monto = round(float(cfg.get("aporte_ahorro_mensual", "0")) * 100)
        meta = round(float(cfg.get("meta_ahorro", "0")) * 100)
    except ValueError:
        return False
    if monto <= 0 or hoy.day < dia:
        return False
    ahorrado = con.execute("SELECT COALESCE(SUM(monto_centavos), 0) FROM aportes_ahorro WHERE borrado = 0").fetchone()[0]
    if meta > 0 and ahorrado >= meta:
        return False
    id_ = f"auto-{hoy:%Y-%m}"
    with transaccion(con):
        cur = con.execute(
            "INSERT OR IGNORE INTO aportes_ahorro (id, fecha, monto_centavos, nota, actualizado) VALUES (?,?,?,?,?)",
            (id_, hoy.isoformat(), min(monto, meta - ahorrado) if meta > 0 else monto, "Aporte automático", ahora_ms()),
        )
    return cur.rowcount > 0
