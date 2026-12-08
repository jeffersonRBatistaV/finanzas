"""Dependencias compartidas por las rutas."""

from __future__ import annotations

import sqlite3
import threading
from collections.abc import Iterator
from datetime import date, datetime

from fastapi import Depends

from app.config import Settings, get_settings
from app.db import conectar, migrar

_lock = threading.Lock()
_conexiones: dict[str, sqlite3.Connection] = {}


_uso = threading.RLock()


def get_db(settings: Settings = Depends(get_settings)) -> Iterator[sqlite3.Connection]:
    """Una conexión compartida, usada por una petición a la vez.

    Es una app de un solo usuario: serializar las peticiones es más simple y seguro
    que repartir conexiones, y sobra en rendimiento.
    """
    with _lock:
        con = _conexiones.get(settings.db_path)
        if con is None:
            con = conectar(settings.db_path)
            migrar(con)
            _conexiones[settings.db_path] = con
    with _uso:
        yield con


def cerrar_conexiones() -> None:
    with _lock:
        for con in _conexiones.values():
            con.close()
        _conexiones.clear()


def hoy(settings: Settings = Depends(get_settings)) -> date:
    return datetime.now(settings.zona).date()
