"""Sincronización con el celular.

- GET /sync?desde=<ms>: todo lo que cambió en el servidor después de esa marca.
- POST /sync: el celular envía sus cambios. Reglas de conflicto:
  * Transacciones leídas del correo: el servidor manda en monto, fecha y comercio;
    el celular solo puede cambiar categoría, nota y borrado.
  * Registros manuales y demás tablas: gana el celular.
  * Las transacciones nuevas pasan por la misma categorización y detección de duplicados.
"""

from __future__ import annotations

import sqlite3
from datetime import date
from typing import Any

from fastapi import APIRouter, Depends
from pydantic import BaseModel, Field

from app.api.deps import get_db
from app.db import TABLAS_SYNC, ahora_ms, transaccion
from app.dominio.registro import Alta, aprender_regla, registrar

router = APIRouter(prefix="/sync", tags=["sincronización"])

# Columnas que el celular puede escribir en cada tabla.
COLUMNAS = {
    "categorias": ("nombre", "tope_centavos", "orden", "borrado"),
    "reglas": ("patron", "categoria_id", "borrado"),
    "cortes_tarjeta": ("balance_centavos", "fecha_limite", "tarjeta", "borrado"),
    "aportes_ahorro": ("fecha", "monto_centavos", "nota", "meta_id", "borrado"),
    "metas": ("nombre", "meta_centavos", "aporte_mensual_centavos", "orden", "borrado"),
    "config": ("valor", "borrado"),
}
COLUMNAS_TX_MANUAL = ("tipo", "monto_centavos", "moneda", "fecha", "comercio", "categoria_id",
                      "nota", "partes", "borrado")
COLUMNAS_TX_CORREO = ("categoria_id", "nota", "partes", "borrado")


class Cambios(BaseModel):
    cambios: dict[str, list[dict[str, Any]]] = Field(default_factory=dict)


@router.get("")
def bajar(desde: int = 0, con: sqlite3.Connection = Depends(get_db)) -> dict:
    ahora = ahora_ms()
    cambios = {
        tabla: [dict(f) for f in con.execute(
            f"SELECT * FROM {tabla} WHERE actualizado > ? AND actualizado <= ?",
            (desde, ahora),
        )]
        for tabla in TABLAS_SYNC
    }
    return {"ahora": ahora, "cambios": cambios}


@router.post("")
def subir(datos: Cambios, con: sqlite3.Connection = Depends(get_db)) -> dict:
    resultados: dict[str, list[dict]] = {}
    for tabla, filas in datos.cambios.items():
        if tabla == "transacciones":
            resultados[tabla] = [_subir_transaccion(con, f) for f in filas]
        elif tabla in COLUMNAS:
            resultados[tabla] = [_subir_generico(con, tabla, f) for f in filas]
        else:
            resultados[tabla] = [{"error": "tabla desconocida"}]
    return {"ahora": ahora_ms(), "resultados": resultados}


def _subir_generico(con: sqlite3.Connection, tabla: str, fila: dict) -> dict:
    id_ = fila.get("id")
    if not id_:
        return {"error": "falta id"}
    cols = [c for c in COLUMNAS[tabla] if c in fila]
    try:
        with transaccion(con):
            existe = con.execute(f"SELECT 1 FROM {tabla} WHERE id = ?", (id_,)).fetchone()
            if existe:
                sets = ", ".join(f"{c} = ?" for c in cols)
                con.execute(
                    f"UPDATE {tabla} SET {sets}{', ' if sets else ''}actualizado = ? WHERE id = ?",
                    [fila[c] for c in cols] + [ahora_ms(), id_],
                )
            else:
                todas = ["id", *cols, "actualizado"]
                con.execute(
                    f"INSERT INTO {tabla} ({', '.join(todas)}) VALUES ({', '.join('?' * len(todas))})",
                    [id_] + [fila[c] for c in cols] + [ahora_ms()],
                )
    except sqlite3.Error as e:
        return {"id": id_, "error": str(e)}
    return {"id": id_, "ok": True}


def _subir_transaccion(con: sqlite3.Connection, fila: dict) -> dict:
    id_ = fila.get("id")
    if not id_:
        return {"error": "falta id"}
    previa = con.execute("SELECT * FROM transacciones WHERE id = ?", (id_,)).fetchone()
    try:
        if previa is None:
            if fila.get("borrado"):
                return {"id": id_, "ok": True, "ignorada": True}
            r = registrar(con, Alta(
                id=id_,
                tipo=fila["tipo"],
                monto_centavos=int(fila["monto_centavos"]),
                moneda=fila.get("moneda", "DOP"),
                fecha=date.fromisoformat(fila["fecha"]),
                comercio=fila.get("comercio", ""),
                fuente=fila.get("fuente", "manual"),
                categoria_id=fila.get("categoria_id") if fila.get("categoria_manual") else None,
                nota=fila.get("nota", ""),
            ))
            return {"id": id_, "ok": True, "duplicado_de": r.duplicado_de,
                    "categoria_id": r.categoria_id}

        cols_permitidas = (COLUMNAS_TX_MANUAL if previa["fuente"] == "manual"
                           else COLUMNAS_TX_CORREO)
        cols = [c for c in cols_permitidas if c in fila]
        categoria_cambio = "categoria_id" in fila and fila["categoria_id"] != previa["categoria_id"]
        with transaccion(con):
            sets = [f"{c} = ?" for c in cols]
            valores = [fila[c] for c in cols]
            if categoria_cambio:
                sets.append("categoria_manual = 1")
            sets.append("actualizado = ?")
            con.execute(
                f"UPDATE transacciones SET {', '.join(sets)} WHERE id = ?",
                [*valores, ahora_ms(), id_],
            )
        if categoria_cambio and fila["categoria_id"] and previa["comercio"]:
            aprender_regla(con, previa["comercio"], fila["categoria_id"])
    except (sqlite3.Error, KeyError, ValueError) as e:
        return {"id": id_, "error": str(e)}
    return {"id": id_, "ok": True}
