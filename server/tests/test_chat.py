import pytest

from app import ia
from app.api import deps
from app.auth import hash_token
from app.config import Settings, get_settings
from app.main import app
from fastapi.testclient import TestClient

TOKEN = "token-de-prueba"


@pytest.fixture
def chat(tmp_path, monkeypatch):
    settings = Settings(db_path=str(tmp_path / "chat.db"), api_token_sha256=hash_token(TOKEN),
                        ia_api_key="clave-falsa", ia_chat_mensajes_dia=2, ia_chat_llamadas_dia=4)
    enviados = []

    def post(con, s, uso, cuerpo):
        enviados.append((uso, cuerpo))
        con.execute("INSERT INTO uso_ia (creado, uso, tokens_entrada, tokens_salida) VALUES (?,?,?,?)",
                    (ia.ahora_ms(), uso, 10, 5))
        return {"choices": [{"message": {"role": "assistant", "content": "Hola", "tool_calls": None}}]}

    monkeypatch.setattr(ia, "_post", post)
    app.dependency_overrides[get_settings] = lambda: settings
    with TestClient(app, headers={"Authorization": f"Bearer {TOKEN}"}) as c:
        yield c, enviados
    app.dependency_overrides.clear()
    deps.cerrar_conexiones()


HOLA = {"mensajes": [{"role": "user", "content": "hola"}]}


def test_reenvia_a_la_ia_con_herramientas(chat):
    c, enviados = chat
    herramienta = {"type": "function", "function": {"name": "resumen", "parameters": {"type": "object"}}}
    r = c.post("/ia/chat", json={**HOLA, "herramientas": [herramienta]})
    assert r.status_code == 200
    assert r.json()["mensaje"] == {"role": "assistant", "content": "Hola"}
    assert r.json()["restantes"] == 1
    uso, cuerpo = enviados[0]
    assert uso == "chat"
    assert cuerpo["tools"] == [herramienta]


def test_tope_de_mensajes_no_cuenta_herramientas(chat):
    c, _ = chat
    assert c.post("/ia/chat", json=HOLA).status_code == 200
    assert c.post("/ia/chat", json={**HOLA, "nuevo": False}).status_code == 200
    assert c.post("/ia/chat", json=HOLA).status_code == 200
    r = c.post("/ia/chat", json=HOLA)
    assert r.status_code == 429
    # Las herramientas siguen hasta el tope total
    assert c.post("/ia/chat", json={**HOLA, "nuevo": False}).status_code == 200
    assert c.post("/ia/chat", json={**HOLA, "nuevo": False}).status_code == 429


def test_el_chat_no_gasta_el_tope_del_lector(chat):
    c, _ = chat
    c.post("/ia/chat", json=HOLA)
    assert c.get("/ia").json()["llamadas_hoy"] == 0
    assert c.get("/ia").json()["chat_hoy"] == 1


def test_sin_clave_no_hay_chat(cliente):
    assert cliente.post("/ia/chat", json=HOLA).status_code == 503


def test_conversacion_vacia(chat):
    c, _ = chat
    assert c.post("/ia/chat", json={"mensajes": []}).status_code == 422
