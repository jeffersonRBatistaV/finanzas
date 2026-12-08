"""Asigna categoría a un comercio según las reglas guardadas."""

from __future__ import annotations

import re
import sqlite3
from dataclasses import dataclass

from app.dominio.texto import normalizar

CATEGORIA_POR_DEFECTO = "otros"


@dataclass(frozen=True)
class Regla:
    patron: str
    categoria_id: str


def coincide(patron: str, comercio_normalizado: str) -> bool:
    """El patrón debe aparecer al inicio de una palabra del comercio.

    'ISL' coincide con 'ISLA VERON' pero no con 'MISLA'; 'OLE' no coincide con 'BOLETOS'.
    Patrones de varias palabras ('UBER EATS') también funcionan.
    """
    p = normalizar(patron)
    if not p:
        return False
    return re.search(rf"(?:^|\s){re.escape(p)}", comercio_normalizado) is not None


def categorizar(comercio: str, reglas: list[Regla], alias: str = "") -> str:
    """Devuelve el id de categoría. Gana la regla más larga (más específica)."""
    textos = [normalizar(comercio), normalizar(alias)]
    mejor: Regla | None = None
    for regla in reglas:
        if any(t and coincide(regla.patron, t) for t in textos):
            if mejor is None or len(normalizar(regla.patron)) > len(normalizar(mejor.patron)):
                mejor = regla
    return mejor.categoria_id if mejor else CATEGORIA_POR_DEFECTO


def cargar_reglas(con: sqlite3.Connection) -> list[Regla]:
    filas = con.execute(
        "SELECT r.patron, r.categoria_id FROM reglas r "
        "JOIN categorias c ON c.id = r.categoria_id "
        "WHERE r.borrado = 0 AND c.borrado = 0"
    ).fetchall()
    return [Regla(f["patron"], f["categoria_id"]) for f in filas]
