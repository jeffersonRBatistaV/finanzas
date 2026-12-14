"""Chat de la app: el servidor solo guarda la clave de la IA y pone el tope diario.

El celular arma la conversación, define las herramientas y las ejecuta con sus propios datos
(ahí viven el límite diario y los compromisos). Aquí solo se reenvía a la IA.
"""

from __future__ import annotations

import sqlite3
from typing import Any

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel, Field

from app import ia
from app.api.deps import get_db
from app.config import Settings, get_settings

router = APIRouter(prefix="/ia", tags=["chat"])

MAX_MENSAJES = 60       # mensajes por llamada (el celular manda ~20 más las herramientas)
MAX_CARACTERES = 60_000  # tope de lo que se reenvía, para no gastar de más


class Pedido(BaseModel):
    mensajes: list[dict[str, Any]] = Field(default_factory=list)
    herramientas: list[dict[str, Any]] = Field(default_factory=list)
    # True cuando el último mensaje es tuyo (no el resultado de una herramienta): cuenta para el tope
    nuevo: bool = True


@router.post("/chat")
def conversar(p: Pedido, con: sqlite3.Connection = Depends(get_db), s: Settings = Depends(get_settings)) -> dict:
    if not ia.disponible(s):
        raise HTTPException(503, "La IA no está configurada en el servidor")
    if not p.mensajes or len(p.mensajes) > MAX_MENSAJES:
        raise HTTPException(422, "Conversación vacía o demasiado larga")
    if sum(len(str(m.get("content") or "")) for m in p.mensajes) > MAX_CARACTERES:
        raise HTTPException(413, "La conversación es demasiado larga: empieza una nueva")
    if p.nuevo and ia.chat_hoy(con, "chat") >= s.ia_chat_mensajes_dia:
        raise HTTPException(429, f"Llegaste al tope de {s.ia_chat_mensajes_dia} mensajes de hoy")
    if ia.chat_hoy(con) >= s.ia_chat_llamadas_dia:
        raise HTTPException(429, "Llegaste al tope de consultas de hoy")
    cuerpo: dict[str, Any] = {
        "model": s.ia_modelo,
        "temperature": 0.3,
        "max_tokens": 900,
        "messages": p.mensajes,
    }
    if p.herramientas:
        cuerpo["tools"] = p.herramientas
    try:
        datos = ia._post(con, s, "chat" if p.nuevo else "chat-herramienta", cuerpo)
        mensaje = datos["choices"][0]["message"]
    except ia.ErrorIA as e:
        raise HTTPException(502, str(e)) from e
    except (KeyError, IndexError) as e:
        raise HTTPException(502, "Respuesta de la IA ilegible") from e
    return {
        "mensaje": {k: mensaje.get(k) for k in ("role", "content", "tool_calls") if mensaje.get(k) is not None},
        "restantes": max(s.ia_chat_mensajes_dia - ia.chat_hoy(con, "chat"), 0),
    }
