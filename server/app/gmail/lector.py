"""Lee los correos nuevos de las fuentes conocidas y los registra.

Se ejecuta con un temporizador de systemd cada 5 minutos:  python -m app.gmail.lector
"""

from __future__ import annotations

import logging
import sqlite3
import sys
from datetime import datetime, timedelta

from app.config import get_settings
from app.db import ahora_ms, conectar, migrar
from app.dominio.registro import alta_desde_movimiento, registrar, registrar_corte
from app.gmail.cliente import Correo
from app.parsers import aviso_tarjeta, paypal, popular
from app.parsers.comun import ErrorDeParser

log = logging.getLogger("finanzas.lector")

REMITENTES = (popular.REMITENTE, "service@intl.paypal.com", aviso_tarjeta.REMITENTE)


def consulta_gmail(desde: str) -> str:
    return f"from:({' OR '.join(REMITENTES)}) after:{desde}"


def procesar(con: sqlite3.Connection, correo: Correo) -> str:
    """Registra un correo y devuelve un resultado corto para el historial."""
    try:
        if popular.es_aviso_consumo(correo.remitente, correo.asunto):
            m = popular.parsear(correo.cuerpo)
            if not m.aprobada:
                return f"ignorado: {m.estatus}"
            r = registrar(con, alta_desde_movimiento(m, "popular", f"gmail:{correo.id}"))
            return "duplicado" if r.duplicado_de else "registrado"
        if popular.es_aviso_ingreso(correo.remitente, correo.asunto):
            registrar(con, alta_desde_movimiento(popular.parsear_ingreso(correo.asunto, correo.cuerpo), "popular",
                                                 f"gmail:{correo.id}"))
            return "ingreso"
        if paypal.es_recibo(correo.remitente, correo.asunto):
            m = paypal.parsear(correo.asunto, correo.cuerpo)
            r = registrar(con, alta_desde_movimiento(m, "paypal_correo", f"gmail:{correo.id}"))
            return "duplicado" if r.duplicado_de else "registrado"
        if aviso_tarjeta.es_aviso(correo.remitente, correo.asunto):
            registrar_corte(con, aviso_tarjeta.parsear(correo.cuerpo), f"gmail:{correo.id}")
            return "corte"
    except ErrorDeParser as e:
        log.warning("No se pudo leer %s (%s): %s", correo.id, correo.asunto, e)
        return f"error: {e}"
    return "ignorado: no aplica"


def ya_procesado(con: sqlite3.Connection, gmail_id: str) -> bool:
    return con.execute(
        "SELECT 1 FROM correos_procesados WHERE gmail_id = ?", (gmail_id,)
    ).fetchone() is not None


def marcar(con: sqlite3.Connection, gmail_id: str, resultado: str) -> None:
    con.execute(
        "INSERT OR REPLACE INTO correos_procesados (gmail_id, resultado, procesado_en) VALUES (?,?,?)",
        (gmail_id, resultado, ahora_ms()),
    )


def desde_efectivo(con: sqlite3.Connection, desde_config: str) -> str:
    """Primera vez: la fecha configurada. Luego: 3 días antes del último correo procesado."""
    ultimo = con.execute("SELECT MAX(procesado_en) FROM correos_procesados").fetchone()[0]
    if not ultimo:
        return desde_config
    fecha = datetime.fromtimestamp(ultimo / 1000) - timedelta(days=3)
    return max(fecha.strftime("%Y/%m/%d"), desde_config)


def _leer_con_reintentos(cliente, srv, gid: str, intentos: int = 4):
    """Gmail limita las consultas por minuto: si se pasa, espera y reintenta."""
    import time

    from googleapiclient.errors import HttpError

    for i in range(intentos):
        try:
            return cliente.leer(srv, gid)
        except HttpError as e:
            if e.resp.status not in (403, 429) or i == intentos - 1 or "Quota" not in str(e):
                raise
            time.sleep(30 * (i + 1))
    raise RuntimeError("inalcanzable")


def ejecutar(desde: str | None = None, releer_omitidos: bool = False) -> dict[str, int]:
    """Lee correos nuevos. Con `releer_omitidos`, vuelve a mirar los que antes no se reconocieron
    (útil cuando se añade un formato nuevo, como los depósitos)."""
    from app.gmail import cliente

    s = get_settings()
    con = conectar(s.db_path)
    migrar(con)
    srv = cliente.servicio(s.gmail_token)
    consulta = consulta_gmail(desde or desde_efectivo(con, s.gmail_desde))
    conteo: dict[str, int] = {}
    for gid in reversed(cliente.listar_ids(srv, consulta)):  # del más viejo al más nuevo
        if ya_procesado(con, gid):
            previo = con.execute("SELECT resultado FROM correos_procesados WHERE gmail_id = ?", (gid,)).fetchone()[0]
            if not (releer_omitidos and previo == "ignorado: no aplica"):
                continue
            con.execute("DELETE FROM correos_procesados WHERE gmail_id = ?", (gid,))
        resultado = procesar(con, _leer_con_reintentos(cliente, srv, gid))
        marcar(con, gid, resultado)
        clave = resultado.split(":")[0]
        conteo[clave] = conteo.get(clave, 0) + 1
    from app.dominio.automatico import aporte_automatico, recategorizar_otros

    hoy = datetime.now(s.zona).date()
    if n := recategorizar_otros(con):
        conteo["recategorizado"] = n
    if aporte_automatico(con, hoy):
        conteo["aporte_ahorro"] = 1
    con.close()
    return conteo


def main() -> int:
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
    try:
        conteo = ejecutar()
    except Exception:
        log.exception("Falló la lectura de Gmail")
        return 1
    log.info("Lectura terminada: %s", conteo or "sin correos nuevos")
    return 0


if __name__ == "__main__":
    sys.exit(main())
