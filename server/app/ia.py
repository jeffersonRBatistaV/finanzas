"""IA de respaldo para el lector (DeepSeek u otra API compatible con OpenAI).

Se usa lo menos posible: las reglas y los parsers van primero porque son gratis.
1. Categorizar comercios que ninguna regla reconoce: todos juntos en una sola consulta;
   la respuesta se guarda como regla, así cada comercio se pregunta una sola vez.
2. Leer correos transaccionales del banco con un formato que los parsers no conocen.
   El monto que devuelve la IA tiene que aparecer en el correo; si no, se descarta.

Cada llamada se anota en `uso_ia` (tokens) y hay un tope diario de llamadas.
"""

from __future__ import annotations

import json
import logging
import re
import sqlite3
import urllib.request
from dataclasses import dataclass
from datetime import date

from app.config import Settings
from app.db import ahora_ms

log = logging.getLogger("finanzas.ia")

MAX_TEXTO = 1800  # caracteres del correo que se envían


class ErrorIA(RuntimeError):
    pass


@dataclass
class Extraccion:
    tipo: str          # gasto | ingreso | reembolso
    monto_centavos: int
    moneda: str
    fecha: date
    comercio: str


def disponible(s: Settings) -> bool:
    return bool(s.ia_api_key.strip())


def llamadas_hoy(con: sqlite3.Connection) -> int:
    """Llamadas del lector hoy (el chat de la app lleva su propia cuenta)."""
    return con.execute(
        "SELECT COUNT(*) FROM uso_ia WHERE date(creado / 1000, 'unixepoch') = date('now') AND uso NOT LIKE 'chat%'"
    ).fetchone()[0]


def chat_hoy(con: sqlite3.Connection, uso: str = "chat%") -> int:
    """Llamadas del chat hoy: 'chat' cuenta tus mensajes; 'chat%' todas, herramientas incluidas."""
    return con.execute(
        "SELECT COUNT(*) FROM uso_ia WHERE date(creado / 1000, 'unixepoch') = date('now') AND uso LIKE ?", (uso,)
    ).fetchone()[0]


def _post(con: sqlite3.Connection, s: Settings, uso: str, cuerpo: dict) -> dict:
    """Llama a /chat/completions y anota los tokens en uso_ia."""
    if "openrouter.ai" in s.ia_url:
        # Razonar gasta max_tokens: corta el JSON del lector y deja vacío el chat.
        # Es un parámetro propio de OpenRouter.
        cuerpo = {**cuerpo, "reasoning": {"enabled": False}}
    req = urllib.request.Request(
        s.ia_url.rstrip("/") + "/chat/completions",
        data=json.dumps(cuerpo).encode(),
        headers={"Authorization": f"Bearer {s.ia_api_key.strip()}", "Content-Type": "application/json"},
    )
    try:
        with urllib.request.urlopen(req, timeout=90) as r:
            datos = json.loads(r.read())
    except Exception as e:  # red, 4xx/5xx
        raise ErrorIA(f"La IA no respondió: {e}") from e
    u = datos.get("usage") or {}
    con.execute(
        "INSERT INTO uso_ia (creado, uso, tokens_entrada, tokens_salida) VALUES (?,?,?,?)",
        (ahora_ms(), uso, int(u.get("prompt_tokens", 0)), int(u.get("completion_tokens", 0))),
    )
    return datos


def _chat(con: sqlite3.Connection, s: Settings, uso: str, sistema: str, usuario: str, max_tokens: int) -> dict:
    if llamadas_hoy(con) >= s.ia_max_llamadas_dia:
        raise ErrorIA("Tope diario de llamadas a la IA alcanzado")
    cuerpo = {
        "model": s.ia_modelo,
        "temperature": 0,
        "max_tokens": max_tokens,
        "response_format": {"type": "json_object"},
        "messages": [{"role": "system", "content": sistema}, {"role": "user", "content": usuario}],
    }
    datos = _post(con, s, uso, cuerpo)
    try:
        return json.loads(datos["choices"][0]["message"]["content"])
    except (KeyError, IndexError, ValueError) as e:
        raise ErrorIA("Respuesta de la IA ilegible") from e


SISTEMA_CATEGORIAS = (
    "Clasificas comercios de República Dominicana en categorías de gasto personal. "
    "Responde solo JSON: {\"comercio exacto\": \"id_categoria\"}. "
    "Usa solo los ids dados; si no sabes, usa \"otros\"."
)


def categorizar_comercios(
    con: sqlite3.Connection, s: Settings, comercios: list[str], categorias: dict[str, str]
) -> dict[str, str]:
    """{comercio: categoria_id} para los comercios dados, en una sola llamada."""
    if not comercios:
        return {}
    usuario = (
        "Categorías: " + ", ".join(f"{k} ({v})" for k, v in categorias.items())
        + "\nComercios:\n" + "\n".join(comercios[:40])
    )
    r = _chat(con, s, "categorias", SISTEMA_CATEGORIAS, usuario, max_tokens=60 + 25 * len(comercios))
    return {c: str(r.get(c, "otros")) for c in comercios if str(r.get(c, "otros")) in categorias}


SISTEMA_CORREO = (
    "Lees notificaciones bancarias. Responde solo JSON con: "
    "{\"es_movimiento\": bool, \"tipo\": \"gasto\"|\"ingreso\"|\"reembolso\", \"monto\": \"1234.56\", "
    "\"moneda\": \"DOP\"|\"USD\", \"fecha\": \"AAAA-MM-DD\", \"comercio\": \"texto corto\"}. "
    "es_movimiento=false si no hay dinero que entre o salga (bloqueos, avisos, publicidad). "
    "Dinero enviado o pagado es gasto; recibido o depositado es ingreso; devuelto es reembolso."
)

_NUM = re.compile(r"\d[\d,]*\.\d{2}")


def extraer_movimiento(con: sqlite3.Connection, s: Settings, asunto: str, texto: str) -> Extraccion | None:
    recorte = texto[:MAX_TEXTO]
    r = _chat(con, s, "correo", SISTEMA_CORREO, f"Asunto: {asunto}\n{recorte}", max_tokens=120)
    if not r.get("es_movimiento"):
        return None
    try:
        monto_txt = str(r["monto"]).replace(",", "")
        centavos = round(float(monto_txt) * 100)
        fecha = date.fromisoformat(str(r["fecha"]))
    except (KeyError, ValueError):
        return None
    # Defensa contra inventos: el monto tiene que estar en el correo
    montos_correo = {round(float(m.replace(",", "")) * 100) for m in _NUM.findall(recorte)}
    if centavos <= 0 or centavos not in montos_correo:
        log.warning("La IA dio un monto que no está en el correo (%s): se descarta", asunto)
        return None
    tipo = r.get("tipo") if r.get("tipo") in ("gasto", "ingreso", "reembolso") else "gasto"
    moneda = "USD" if r.get("moneda") == "USD" else "DOP"
    comercio = str(r.get("comercio") or asunto)[:60]
    return Extraccion(tipo, centavos, moneda, fecha, comercio)
