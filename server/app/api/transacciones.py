"""Gastos, reembolsos, pagos a la tarjeta y notificaciones de PayPal del celular."""

from __future__ import annotations

import sqlite3
import uuid
from datetime import date
from typing import Literal

from fastapi import APIRouter, Depends, HTTPException, Query
from pydantic import BaseModel, Field, field_validator

from app.api.deps import get_db
from app.db import ahora_ms, transaccion
from app.dominio.registro import Alta, aprender_regla, registrar

router = APIRouter(prefix="/transacciones", tags=["transacciones"])


class NuevaTransaccion(BaseModel):
    id: str | None = Field(None, description="UUID creado en el celular (hace la alta idempotente)")
    tipo: Literal["gasto", "reembolso", "pago_tarjeta", "ingreso"]
    monto_centavos: int = Field(gt=0)
    moneda: Literal["DOP", "USD"] = "DOP"
    fecha: date
    comercio: str = ""
    categoria_id: str | None = None
    nota: str = ""
    fuente: Literal["manual", "paypal_notif"] = "manual"

    @field_validator("id")
    @classmethod
    def _uuid(cls, v: str | None) -> str | None:
        if v is not None:
            uuid.UUID(v)
        return v


class CambioTransaccion(BaseModel):
    categoria_id: str | None = None
    nota: str | None = None
    borrado: bool | None = None
    aprender: bool = Field(True, description="Guardar comercio -> categoría como regla nueva")


def fila_a_dict(f: sqlite3.Row) -> dict:
    d = dict(f)
    d["borrado"] = bool(d["borrado"])
    d["categoria_manual"] = bool(d["categoria_manual"])
    return d


@router.get("")
def listar(
    desde: date | None = None,
    hasta: date | None = None,
    categoria_id: str | None = None,
    incluir_duplicados: bool = False,
    limite: int = Query(200, le=1000),
    con: sqlite3.Connection = Depends(get_db),
) -> list[dict]:
    sql = "SELECT * FROM transacciones WHERE borrado = 0"
    params: list = []
    if desde:
        sql += " AND fecha >= ?"
        params.append(desde.isoformat())
    if hasta:
        sql += " AND fecha <= ?"
        params.append(hasta.isoformat())
    if categoria_id:
        sql += " AND categoria_id = ?"
        params.append(categoria_id)
    if not incluir_duplicados:
        sql += " AND duplicado_de IS NULL"
    sql += " ORDER BY fecha DESC, actualizado DESC LIMIT ?"
    params.append(limite)
    return [fila_a_dict(f) for f in con.execute(sql, params)]


@router.post("", status_code=201)
def crear(datos: NuevaTransaccion, con: sqlite3.Connection = Depends(get_db)) -> dict:
    if datos.categoria_id and not _existe_categoria(con, datos.categoria_id):
        raise HTTPException(422, "Categoría desconocida")
    r = registrar(con, Alta(
        id=datos.id, tipo=datos.tipo, monto_centavos=datos.monto_centavos, moneda=datos.moneda,
        fecha=datos.fecha, comercio=datos.comercio.strip(), fuente=datos.fuente,
        categoria_id=datos.categoria_id, nota=datos.nota,
    ))
    return {"id": r.id, "nueva": r.nueva, "duplicado_de": r.duplicado_de,
            "categoria_id": r.categoria_id}


@router.patch("/{id_}")
def cambiar(id_: str, cambio: CambioTransaccion, con: sqlite3.Connection = Depends(get_db)) -> dict:
    fila = con.execute("SELECT * FROM transacciones WHERE id = ?", (id_,)).fetchone()
    if fila is None:
        raise HTTPException(404, "No existe")
    if cambio.categoria_id is not None and not _existe_categoria(con, cambio.categoria_id):
        raise HTTPException(422, "Categoría desconocida")
    with transaccion(con):
        if cambio.categoria_id is not None:
            con.execute(
                "UPDATE transacciones SET categoria_id = ?, categoria_manual = 1 WHERE id = ?",
                (cambio.categoria_id, id_),
            )
        if cambio.nota is not None:
            con.execute("UPDATE transacciones SET nota = ? WHERE id = ?", (cambio.nota, id_))
        if cambio.borrado is not None:
            con.execute(
                "UPDATE transacciones SET borrado = ? WHERE id = ?", (int(cambio.borrado), id_)
            )
        con.execute("UPDATE transacciones SET actualizado = ? WHERE id = ?", (ahora_ms(), id_))
    if cambio.categoria_id is not None and cambio.aprender and fila["comercio"]:
        aprender_regla(con, fila["comercio"], cambio.categoria_id)
    return fila_a_dict(con.execute("SELECT * FROM transacciones WHERE id = ?", (id_,)).fetchone())


def _existe_categoria(con: sqlite3.Connection, cid: str) -> bool:
    return con.execute(
        "SELECT 1 FROM categorias WHERE id = ? AND borrado = 0", (cid,)
    ).fetchone() is not None
