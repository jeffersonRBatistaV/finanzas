"""Actualizaciones de la app Android, servidas desde el VPS.

GitHub Actions sube cada APK firmado con PUT /app/apk (token de subida, distinto del de la
app). La app consulta GET /app/version y, si hay una versión más nueva, baja GET /app/apk.
"""

from __future__ import annotations

import hashlib
import hmac
import json
import os
from pathlib import Path

from fastapi import APIRouter, Depends, Header, HTTPException, Request, status
from fastapi.responses import FileResponse
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer

from app.auth import hash_token
from app.config import Settings, get_settings

MAX_BYTES = 50 * 1024 * 1024
APK = "finanzas.apk"
VERSION = "version.json"

publico = APIRouter(prefix="/app", tags=["actualizacion"])  # con el token de la app
subida = APIRouter(prefix="/app", tags=["actualizacion"])  # con el token de subida

_bearer = HTTPBearer(auto_error=False)


def _carpeta(settings: Settings) -> Path:
    return Path(settings.apk_dir)


def _leer_version(settings: Settings) -> dict:
    archivo = _carpeta(settings) / VERSION
    if not archivo.exists() or not (_carpeta(settings) / APK).exists():
        raise HTTPException(status.HTTP_404_NOT_FOUND, "Aún no hay ninguna versión publicada")
    return json.loads(archivo.read_text(encoding="utf-8"))


@publico.get("/version")
def version(settings: Settings = Depends(get_settings)) -> dict:
    return _leer_version(settings)


@publico.get("/apk")
def apk(settings: Settings = Depends(get_settings)) -> FileResponse:
    v = _leer_version(settings)
    return FileResponse(
        _carpeta(settings) / APK,
        media_type="application/vnd.android.package-archive",
        filename=f"finanzas-{v['version_name']}.apk",
    )


def requerir_token_subida(
    cred: HTTPAuthorizationCredentials | None = Depends(_bearer),
    settings: Settings = Depends(get_settings),
) -> None:
    esperado = settings.subida_token_sha256.strip().lower()
    if not esperado:
        raise HTTPException(status.HTTP_503_SERVICE_UNAVAILABLE, "Token de subida no configurado")
    if cred is None or not hmac.compare_digest(hash_token(cred.credentials), esperado):
        raise HTTPException(status.HTTP_401_UNAUTHORIZED, "Token inválido")


@subida.put("/apk", dependencies=[Depends(requerir_token_subida)])
async def subir_apk(
    request: Request,
    x_version_code: int = Header(..., ge=1),
    x_version_name: str = Header(..., min_length=1, max_length=40),
    settings: Settings = Depends(get_settings),
) -> dict:
    carpeta = _carpeta(settings)
    carpeta.mkdir(parents=True, exist_ok=True)
    temporal = carpeta / f".{APK}.subiendo"
    h = hashlib.sha256()
    tamano = 0
    try:
        with temporal.open("wb") as f:
            async for trozo in request.stream():
                tamano += len(trozo)
                if tamano > MAX_BYTES:
                    raise HTTPException(status.HTTP_413_REQUEST_ENTITY_TOO_LARGE, "APK demasiado grande")
                h.update(trozo)
                f.write(trozo)
        with temporal.open("rb") as f:
            if f.read(4) != b"PK\x03\x04":
                raise HTTPException(status.HTTP_400_BAD_REQUEST, "No parece un APK")
        info = {
            "version_code": x_version_code,
            "version_name": x_version_name,
            "sha256": h.hexdigest(),
            "tamano": tamano,
        }
        os.replace(temporal, carpeta / APK)
        (carpeta / f".{VERSION}.tmp").write_text(json.dumps(info), encoding="utf-8")
        os.replace(carpeta / f".{VERSION}.tmp", carpeta / VERSION)
        return info
    finally:
        temporal.unlink(missing_ok=True)
