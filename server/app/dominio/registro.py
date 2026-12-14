"""Alta de transacciones: categoriza, detecta duplicados y guarda.

Lo usan el lector de Gmail, la API (registros manuales y notificaciones del celular).
"""

from __future__ import annotations

import sqlite3
from dataclasses import dataclass
from datetime import date

from app.db import ahora_ms, leer_config, nuevo_id, transaccion
from app.dominio.categorizar import cargar_reglas, categorizar
from app.dominio.duplicados import DIAS_TOLERANCIA, Candidato, buscar_original, prioridad
from app.parsers.comun import CorteTarjeta, Movimiento


@dataclass
class Alta:
    tipo: str
    monto_centavos: int
    moneda: str
    fecha: date
    comercio: str
    fuente: str
    alias: str = ""
    tarjeta: str = ""
    id_externo: str | None = None
    categoria_id: str | None = None   # si viene, se respeta (categoría elegida a mano)
    nota: str = ""
    id: str | None = None


def alta_desde_movimiento(m: Movimiento, fuente: str, id_externo: str) -> Alta:
    """Convierte un aviso leído del correo en un alta. Monto en pesos si se conoce."""
    monto, moneda = m.monto_centavos, m.moneda
    if m.monto_dop_centavos is not None:
        monto, moneda = m.monto_dop_centavos, "DOP"
    return Alta(
        tipo="ingreso" if m.es_ingreso else "consumo_credito" if m.es_credito else "gasto",
        monto_centavos=monto,
        moneda=moneda,
        fecha=m.fecha,
        comercio=m.comercio,
        alias=m.alias,
        fuente=fuente,
        tarjeta=m.tarjeta,
        id_externo=m.id_externo or id_externo,
    )


def _candidatos_cercanos(con: sqlite3.Connection, alta: Alta) -> list[Candidato]:
    filas = con.execute(
        "SELECT id, monto_centavos, moneda, fecha, comercio, alias, fuente FROM transacciones "
        "WHERE borrado = 0 AND duplicado_de IS NULL AND tipo IN ('gasto','consumo_credito') "
        "AND fecha BETWEEN date(?, ?) AND date(?, ?)",
        (
            alta.fecha.isoformat(), f"-{DIAS_TOLERANCIA} day",
            alta.fecha.isoformat(), f"+{DIAS_TOLERANCIA} day",
        ),
    ).fetchall()
    return [
        Candidato(f["id"], f["monto_centavos"], f["moneda"], date.fromisoformat(f["fecha"]),
                  f["comercio"], f["alias"], f["fuente"])
        for f in filas
    ]


@dataclass
class ResultadoAlta:
    id: str
    nueva: bool                # False si ya existía (mismo id o id_externo)
    duplicado_de: str | None
    categoria_id: str | None


def registrar(con: sqlite3.Connection, alta: Alta) -> ResultadoAlta:
    """Guarda la transacción. Es idempotente por `id` y por `id_externo`."""
    with transaccion(con):
        previa = None
        if alta.id:
            previa = con.execute("SELECT * FROM transacciones WHERE id = ?", (alta.id,)).fetchone()
        if previa is None and alta.id_externo:
            previa = con.execute(
                "SELECT * FROM transacciones WHERE id_externo = ?", (alta.id_externo,)
            ).fetchone()
        if previa is not None:
            return ResultadoAlta(previa["id"], False, previa["duplicado_de"], previa["categoria_id"])

        id_ = alta.id or nuevo_id()
        categoria = alta.categoria_id
        manual = categoria is not None
        if alta.tipo in ("gasto", "reembolso", "consumo_credito") and categoria is None:
            categoria = categorizar(alta.comercio, cargar_reglas(con), alias=alta.alias)

        duplicado_de = None
        reemplaza: str | None = None  # registro previo que pasa a ser el duplicado
        if alta.tipo in ("gasto", "consumo_credito"):
            nuevo = Candidato(id_, alta.monto_centavos, alta.moneda, alta.fecha, alta.comercio,
                              alta.alias, alta.fuente)
            tasa = float(leer_config(con)["tasa_usd_dop"])
            original = buscar_original(nuevo, _candidatos_cercanos(con, alta), tasa)
            if original is not None and prioridad(nuevo) < prioridad(original):
                # Llega el aviso del banco (RD$) después de la notificación de PayPal (US$):
                # el del banco queda como original.
                reemplaza = original.id
            elif original is not None:
                duplicado_de = original.id
                # El original toma el alias si no tenía, para mostrar ambos nombres.
                if alta.alias or alta.comercio:
                    con.execute(
                        "UPDATE transacciones SET alias = CASE WHEN alias = '' THEN ? ELSE alias END, "
                        "actualizado = ? WHERE id = ?",
                        (alta.alias or alta.comercio, ahora_ms(), original.id),
                    )

        con.execute(
            "INSERT INTO transacciones (id, tipo, monto_centavos, moneda, fecha, comercio, alias, "
            "categoria_id, categoria_manual, fuente, id_externo, tarjeta, duplicado_de, nota, "
            "actualizado) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
            (id_, alta.tipo, alta.monto_centavos, alta.moneda, alta.fecha.isoformat(),
             alta.comercio, alta.alias, categoria, int(manual), alta.fuente, alta.id_externo,
             alta.tarjeta, duplicado_de, alta.nota, ahora_ms()),
        )
        if reemplaza:
            previo = con.execute(
                "SELECT comercio, categoria_id, categoria_manual FROM transacciones WHERE id = ?",
                (reemplaza,),
            ).fetchone()
            con.execute(
                "UPDATE transacciones SET duplicado_de = ?, actualizado = ? "
                "WHERE id = ? OR duplicado_de = ?",
                (id_, ahora_ms(), reemplaza, reemplaza),
            )
            # Conserva la categoría que el usuario eligió en el registro anterior.
            if previo["categoria_manual"]:
                con.execute(
                    "UPDATE transacciones SET categoria_id = ?, categoria_manual = 1 WHERE id = ?",
                    (previo["categoria_id"], id_),
                )
                categoria = previo["categoria_id"]
            con.execute(
                "UPDATE transacciones SET alias = CASE WHEN alias = '' THEN ? ELSE alias END "
                "WHERE id = ?",
                (previo["comercio"], id_),
            )
        return ResultadoAlta(id_, True, duplicado_de, categoria)


def registrar_corte(con: sqlite3.Connection, corte: CorteTarjeta, id_externo: str) -> str:
    """Guarda o actualiza el corte según su fecha límite."""
    with transaccion(con):
        fila = con.execute(
            "SELECT id FROM cortes_tarjeta WHERE fecha_limite = ?", (corte.fecha_limite.isoformat(),)
        ).fetchone()
        if fila:
            con.execute(
                "UPDATE cortes_tarjeta SET balance_centavos = ?, tarjeta = ?, actualizado = ?, "
                "borrado = 0 WHERE id = ?",
                (corte.balance_centavos, corte.tarjeta, ahora_ms(), fila["id"]),
            )
            return fila["id"]
        id_ = nuevo_id()
        con.execute(
            "INSERT INTO cortes_tarjeta (id, balance_centavos, fecha_limite, tarjeta, id_externo, "
            "actualizado) VALUES (?,?,?,?,?,?)",
            (id_, corte.balance_centavos, corte.fecha_limite.isoformat(), corte.tarjeta,
             id_externo, ahora_ms()),
        )
        return id_


def aprender_regla(con: sqlite3.Connection, comercio: str, categoria_id: str) -> str | None:
    """Guarda 'comercio -> categoría' como regla nueva (cuando el usuario elige la categoría)."""
    from app.dominio.texto import normalizar, sin_pasarela

    patron = sin_pasarela(normalizar(comercio))
    if len(patron) < 3:
        return None
    with transaccion(con):
        existe = con.execute(
            "SELECT id FROM reglas WHERE patron = ? AND borrado = 0", (patron,)
        ).fetchone()
        if existe:
            con.execute(
                "UPDATE reglas SET categoria_id = ?, actualizado = ? WHERE id = ?",
                (categoria_id, ahora_ms(), existe["id"]),
            )
            return existe["id"]
        id_ = nuevo_id()
        con.execute(
            "INSERT INTO reglas (id, patron, categoria_id, actualizado) VALUES (?,?,?,?)",
            (id_, patron, categoria_id, ahora_ms()),
        )
        return id_
