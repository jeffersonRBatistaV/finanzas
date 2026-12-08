import pytest
from fastapi.testclient import TestClient

from app.api import deps
from app.auth import hash_token
from app.config import Settings, get_settings
from app.db import conectar, migrar
from app.main import app

TOKEN = "token-de-prueba"


@pytest.fixture
def con():
    c = conectar(":memory:")
    migrar(c)
    yield c
    c.close()


@pytest.fixture
def cliente(tmp_path):
    settings = Settings(db_path=str(tmp_path / "prueba.db"), api_token_sha256=hash_token(TOKEN))
    app.dependency_overrides[get_settings] = lambda: settings
    with TestClient(app, headers={"Authorization": f"Bearer {TOKEN}"}) as c:
        yield c
    app.dependency_overrides.clear()
    deps.cerrar_conexiones()
