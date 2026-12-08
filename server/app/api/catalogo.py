"""Categorías, topes, reglas de comercio, configuración y aportes de ahorro."""

from __future__ import annotations

import re
import sqlite3
from datetime import date

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel, Field

from app.api.deps import get_db
from app.db import CONFIG_INICIAL, ahora_ms, nuevo_id, transaccion
from app.dominio.texto import normalizar

router = APIRouter(tags=["catálogo"])


# ---------- Categorías y topes ----------

class Categoria(BaseModel):
    nombre: str = Field(min_length=1, max_length=60)
    tope_centavos: int | None = Field(None, ge=0)
    orden: int = 0


@router.get("/categorias")
def categorias(con: sqlite3.Connection = Depends(get_db)) -> list[dict]:
    return [dict(f) for f in con.execute(
        "SELECT id, nombre, tope_centavos, orden FROM categorias WHERE borrado = 0 ORDER BY orden"
    )]


@router.post("/categorias", status_code=201)
def crear_categoria(c: Categoria, con: sqlite3.Connection = Depends(get_db)) -> dict:
    cid = re.sub(r"\s+", "_", normalizar(c.nombre).lower()) or nuevo_id()
    if con.execute("SELECT 1 FROM categorias WHERE id = ?", (cid,)).fetchone():
        cid = nuevo_id()
    with transaccion(con):
        con.execute(
            "INSERT INTO categorias (id, nombre, tope_centavos, orden, actualizado) VALUES (?,?,?,?,?)",
            (cid, c.nombre, c.tope_centavos, c.orden, ahora_ms()),
        )
    return {"id": cid, **c.model_dump()}


@router.put("/categorias/{cid}")
def editar_categoria(cid: str, c: Categoria, con: sqlite3.Connection = Depends(get_db)) -> dict:
    with transaccion(con):
        n = con.execute(
            "UPDATE categorias SET nombre = ?, tope_centavos = ?, orden = ?, actualizado = ? "
            "WHERE id = ? AND borrado = 0",
            (c.nombre, c.tope_centavos, c.orden, ahora_ms(), cid),
        ).rowcount
    if not n:
        raise HTTPException(404, "No existe")
    return {"id": cid, **c.model_dump()}


# ---------- Reglas ----------

class Regla(BaseModel):
    patron: str = Field(min_length=2, max_length=60)
    categoria_id: str


@router.get("/reglas")
def reglas(con: sqlite3.Connection = Depends(get_db)) -> list[dict]:
    return [dict(f) for f in con.execute(
        "SELECT id, patron, categoria_id FROM reglas WHERE borrado = 0 ORDER BY categoria_id, patron"
    )]


@router.post("/reglas", status_code=201)
def crear_regla(r: Regla, con: sqlite3.Connection = Depends(get_db)) -> dict:
    if not con.execute("SELECT 1 FROM categorias WHERE id = ?", (r.categoria_id,)).fetchone():
        raise HTTPException(422, "Categoría desconocida")
    rid = nuevo_id()
    with transaccion(con):
        con.execute(
            "INSERT INTO reglas (id, patron, categoria_id, actualizado) VALUES (?,?,?,?)",
            (rid, normalizar(r.patron), r.categoria_id, ahora_ms()),
        )
    return {"id": rid, "patron": normalizar(r.patron), "categoria_id": r.categoria_id}


@router.delete("/reglas/{rid}", status_code=204)
def borrar_regla(rid: str, con: sqlite3.Connection = Depends(get_db)) -> None:
    with transaccion(con):
        con.execute("UPDATE reglas SET borrado = 1, actualizado = ? WHERE id = ?", (ahora_ms(), rid))


# ---------- Configuración ----------

class Valor(BaseModel):
    valor: str = Field(max_length=200)


@router.get("/config")
def config(con: sqlite3.Connection = Depends(get_db)) -> dict[str, str]:
    from app.db import leer_config
    return leer_config(con)


@router.put("/config/{clave}")
def poner_config(clave: str, v: Valor, con: sqlite3.Connection = Depends(get_db)) -> dict:
    if clave not in CONFIG_INICIAL:
        raise HTTPException(404, "Clave desconocida")
    try:
        float(v.valor)
    except ValueError as e:
        raise HTTPException(422, "El valor debe ser numérico") from e
    with transaccion(con):
        con.execute(
            "INSERT INTO config (id, valor, actualizado) VALUES (?,?,?) "
            "ON CONFLICT(id) DO UPDATE SET valor = excluded.valor, actualizado = excluded.actualizado",
            (clave, v.valor, ahora_ms()),
        )
    return {clave: v.valor}


# ---------- Ahorro ----------

class Aporte(BaseModel):
    id: str | None = None
    fecha: date
    monto_centavos: int = Field(gt=0)
    nota: str = ""


@router.get("/ahorro")
def aportes(con: sqlite3.Connection = Depends(get_db)) -> list[dict]:
    return [dict(f) for f in con.execute(
        "SELECT id, fecha, monto_centavos, nota FROM aportes_ahorro WHERE borrado = 0 ORDER BY fecha"
    )]


@router.post("/ahorro", status_code=201)
def aportar(a: Aporte, con: sqlite3.Connection = Depends(get_db)) -> dict:
    aid = a.id or nuevo_id()
    with transaccion(con):
        con.execute(
            "INSERT OR IGNORE INTO aportes_ahorro (id, fecha, monto_centavos, nota, actualizado) "
            "VALUES (?,?,?,?,?)",
            (aid, a.fecha.isoformat(), a.monto_centavos, a.nota, ahora_ms()),
        )
    return {"id": aid}
