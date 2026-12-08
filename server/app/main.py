"""Aplicación FastAPI."""

from __future__ import annotations

import sqlite3
from contextlib import asynccontextmanager
from datetime import date

from fastapi import Depends, FastAPI

from app import __version__
from app.api import actualizacion, catalogo, sync, transacciones
from app.api.deps import cerrar_conexiones, get_db, hoy
from app.auth import requerir_token
from app.dominio.resumen import resumen


@asynccontextmanager
async def ciclo_de_vida(_: FastAPI):
    yield
    cerrar_conexiones()


app = FastAPI(title="Finanzas", version=__version__, lifespan=ciclo_de_vida)

protegido = [Depends(requerir_token)]
app.include_router(transacciones.router, dependencies=protegido)
app.include_router(catalogo.router, dependencies=protegido)
app.include_router(sync.router, dependencies=protegido)
app.include_router(actualizacion.publico, dependencies=protegido)
app.include_router(actualizacion.subida)


@app.get("/salud", tags=["sistema"])
def salud() -> dict:
    return {"ok": True, "version": __version__}


@app.get("/resumen", tags=["panel"], dependencies=protegido)
def ver_resumen(
    fecha: date | None = None,
    hoy_: date = Depends(hoy),
    con: sqlite3.Connection = Depends(get_db),
) -> dict:
    return resumen(con, fecha or hoy_).a_dict()
