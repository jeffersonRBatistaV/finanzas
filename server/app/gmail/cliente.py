"""Acceso a Gmail con OAuth y permiso de solo lectura."""

from __future__ import annotations

import base64
from dataclasses import dataclass
from email.utils import parseaddr
from pathlib import Path

ALCANCES = ["https://www.googleapis.com/auth/gmail.readonly"]


@dataclass
class Correo:
    id: str
    remitente: str
    asunto: str
    cuerpo: str  # HTML si lo hay; si no, texto plano


def autorizar_en_local(client_secret: str, token: str) -> None:
    """Abre el navegador para dar permiso y guarda el token. Se corre una vez, en tu PC."""
    from google_auth_oauthlib.flow import InstalledAppFlow

    flujo = InstalledAppFlow.from_client_secrets_file(client_secret, ALCANCES)
    cred = flujo.run_local_server(port=0, prompt="consent", access_type="offline")
    Path(token).parent.mkdir(parents=True, exist_ok=True)
    Path(token).write_text(cred.to_json(), encoding="utf-8")


def servicio(token: str):
    from google.auth.transport.requests import Request
    from google.oauth2.credentials import Credentials
    from googleapiclient.discovery import build

    cred = Credentials.from_authorized_user_file(token, ALCANCES)
    if not cred.valid:
        if cred.expired and cred.refresh_token:
            cred.refresh(Request())
            Path(token).write_text(cred.to_json(), encoding="utf-8")
        else:
            raise RuntimeError("Token de Gmail inválido: vuelve a correr la autorización")
    return build("gmail", "v1", credentials=cred, cache_discovery=False)


def listar_ids(srv, consulta: str, maximo: int = 500) -> list[str]:
    ids: list[str] = []
    pagina = None
    while len(ids) < maximo:
        resp = srv.users().messages().list(
            userId="me", q=consulta, pageToken=pagina, maxResults=min(100, maximo - len(ids))
        ).execute()
        ids += [m["id"] for m in resp.get("messages", [])]
        pagina = resp.get("nextPageToken")
        if not pagina:
            break
    return ids


def _decodificar(data: str) -> str:
    return base64.urlsafe_b64decode(data + "=" * (-len(data) % 4)).decode("utf-8", "replace")


def _partes(parte: dict):
    yield parte
    for p in parte.get("parts", []) or []:
        yield from _partes(p)


def extraer_cuerpo(payload: dict) -> str:
    html = texto = ""
    for p in _partes(payload):
        data = (p.get("body") or {}).get("data")
        if not data:
            continue
        if p.get("mimeType") == "text/html" and not html:
            html = _decodificar(data)
        elif p.get("mimeType") == "text/plain" and not texto:
            texto = _decodificar(data)
    return html or texto


def leer(srv, gmail_id: str) -> Correo:
    msg = srv.users().messages().get(userId="me", id=gmail_id, format="full").execute()
    cabeceras = {h["name"].lower(): h["value"] for h in msg["payload"].get("headers", [])}
    return Correo(
        id=gmail_id,
        remitente=parseaddr(cabeceras.get("from", ""))[1].lower(),
        asunto=cabeceras.get("subject", ""),
        cuerpo=extraer_cuerpo(msg["payload"]),
    )
