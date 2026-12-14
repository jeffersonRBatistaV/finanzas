import uuid

import pytest
from fastapi.testclient import TestClient

from app.main import app


def test_salud_sin_token():
    with TestClient(app) as c:
        assert c.get("/salud").json()["ok"] is True


def test_sin_token_rechaza(cliente):
    r = cliente.get("/resumen", headers={"Authorization": "Bearer otro"})
    assert r.status_code == 401
    r = cliente.get("/resumen", headers={"Authorization": ""})
    assert r.status_code == 401


def gasto(cliente, monto, comercio, fecha="2026-12-07", **extra):
    r = cliente.post("/transacciones", json={
        "tipo": "gasto", "monto_centavos": monto, "fecha": fecha, "comercio": comercio, **extra,
    })
    assert r.status_code == 201, r.text
    return r.json()


def test_gasto_manual_y_resumen(cliente):
    cliente.put("/config/ingreso_quincena_30", json={"valor": "20000"})
    cliente.put("/config/apartado_quincena_30", json={"valor": "1000"})
    gasto(cliente, 400000, "Shell Naco")
    r = cliente.get("/resumen", params={"fecha": "2026-12-07"}).json()
    comb = next(c for c in r["categorias"] if c["id"] == "combustible")
    assert comb["gastado"] == 4000
    assert comb["nivel"] == "aviso"  # 4000 / 4750 = 84 %
    assert r["quincena_inicio"] == "2026-11-30"
    assert r["proximo_cobro"] == "2026-12-15"
    # Quincena del cobro del 30: ingreso 20,000 - apartado 1,000 - gasto 4,000
    assert r["disponible"] == 15000

    gasto(cliente, 100000, "Texaco")
    comb = next(c for c in cliente.get("/resumen", params={"fecha": "2026-12-07"}).json()["categorias"]
                if c["id"] == "combustible")
    assert comb["nivel"] == "excedido"


def test_reembolso_resta(cliente):
    gasto(cliente, 1200000, "Viamar")
    cliente.post("/transacciones", json={
        "tipo": "reembolso", "monto_centavos": 1200000, "fecha": "2026-12-08",
        "comercio": "Viamar", "categoria_id": "vehiculo",
    })
    r = cliente.get("/resumen", params={"fecha": "2026-12-08"}).json()
    assert next(c for c in r["categorias"] if c["id"] == "vehiculo")["gastado"] == 0


def test_alta_idempotente(cliente):
    id_ = str(uuid.uuid4())
    a = gasto(cliente, 5000, "Uber Eats", id=id_)
    b = gasto(cliente, 5000, "Uber Eats", id=id_)
    assert a["nueva"] and not b["nueva"]
    assert len(cliente.get("/transacciones").json()) == 1


def test_cambiar_categoria_aprende_regla(cliente):
    t = gasto(cliente, 30000, "Lavanderia Rosa")
    assert t["categoria_id"] == "otros"
    r = cliente.patch(f"/transacciones/{t['id']}", json={"categoria_id": "compras"})
    assert r.json()["categoria_manual"] is True
    t2 = gasto(cliente, 45000, "LAVANDERIA ROSA PIANTINI", fecha="2026-12-20")
    assert t2["categoria_id"] == "compras"


def test_editar_tope(cliente):
    r = cliente.put("/categorias/comida", json={"nombre": "Comida y delivery",
                                                "tope_centavos": 200000, "orden": 1})
    assert r.status_code == 200
    cats = {c["id"]: c for c in cliente.get("/categorias").json()}
    assert cats["comida"]["tope_centavos"] == 200000


def test_tarjeta_y_ahorro(cliente):
    cliente.post("/ahorro", json={"fecha": "2026-12-16", "monto_centavos": 275000})
    cliente.post("/transacciones", json={"tipo": "pago_tarjeta", "monto_centavos": 1200000,
                                         "fecha": "2026-12-20"})
    r = cliente.get("/resumen", params={"fecha": "2026-12-20"}).json()
    assert r["ahorro"]["ahorrado"] == 2750
    assert r["ahorro"]["meses_restantes"] == 7  # faltan 17,250 a 2,750 por mes
    assert r["tarjeta"]["balance_corte"] is None


def test_config(cliente):
    assert cliente.put("/config/meta_ahorro", json={"valor": "30000"}).status_code == 200
    assert cliente.get("/config").json()["meta_ahorro"] == "30000"
    assert cliente.put("/config/inventada", json={"valor": "1"}).status_code == 404
    assert cliente.put("/config/meta_ahorro", json={"valor": "abc"}).status_code == 422


class TestSync:
    def test_bajar_todo_y_luego_incremental(self, cliente):
        r = cliente.get("/sync", params={"desde": 0}).json()
        assert len(r["cambios"]["categorias"]) == 7
        marca = r["ahora"]
        r2 = cliente.get("/sync", params={"desde": marca}).json()
        assert all(len(v) == 0 for v in r2["cambios"].values())
        gasto(cliente, 1000, "Pan")
        r3 = cliente.get("/sync", params={"desde": marca}).json()
        assert len(r3["cambios"]["transacciones"]) == 1

    def test_subir_transaccion_nueva_y_editarla(self, cliente):
        id_ = str(uuid.uuid4())
        fila = {"id": id_, "tipo": "gasto", "monto_centavos": 25000, "moneda": "DOP",
                "fecha": "2026-12-07", "comercio": "Uber Eats", "fuente": "manual"}
        r = cliente.post("/sync", json={"cambios": {"transacciones": [fila]}}).json()
        assert r["resultados"]["transacciones"][0]["categoria_id"] == "comida"
        fila["monto_centavos"] = 30000
        cliente.post("/sync", json={"cambios": {"transacciones": [fila]}})
        t = cliente.get("/transacciones").json()[0]
        assert t["monto_centavos"] == 30000

    def test_celular_no_cambia_monto_de_correo(self, cliente, tmp_path):
        from datetime import date

        from app.api.deps import _conexiones
        from app.dominio.registro import Alta, registrar

        cliente.get("/salud")
        cliente.get("/categorias")  # abre la conexión
        con = next(iter(_conexiones.values()))
        r = registrar(con, Alta(tipo="gasto", monto_centavos=50330, moneda="DOP",
                                fecha=date(2026, 12, 1), comercio="PANADERIA", fuente="popular",
                                id_externo="gmail:x"))
        cliente.post("/sync", json={"cambios": {"transacciones": [
            {"id": r.id, "monto_centavos": 1, "categoria_id": "compras"}]}})
        t = cliente.get("/transacciones").json()[0]
        assert t["monto_centavos"] == 50330
        assert t["categoria_id"] == "compras"

    def test_notificacion_paypal_duplicada(self, cliente):
        gasto(cliente, 34319, "PAYPAL *DEEPSEERWEA")
        r = gasto(cliente, 34319, "DeepSeek", fuente="paypal_notif")
        assert r["duplicado_de"] is not None
        assert len(cliente.get("/transacciones").json()) == 1

    def test_subir_tabla_generica(self, cliente):
        aid = str(uuid.uuid4())
        r = cliente.post("/sync", json={"cambios": {
            "aportes_ahorro": [{"id": aid, "fecha": "2026-12-16", "monto_centavos": 275000}],
            "inventada": [{"id": "x"}],
        }}).json()
        assert r["resultados"]["aportes_ahorro"][0]["ok"]
        assert "error" in r["resultados"]["inventada"][0]


def test_banco_despues_de_notificacion_usd_queda_como_original(cliente):
    notif = cliente.post("/transacciones", json={
        "tipo": "gasto", "monto_centavos": 530, "moneda": "USD", "fecha": "2026-12-07",
        "comercio": "Hangzhou DeepSeek", "fuente": "paypal_notif",
    }).json()
    cliente.patch(f"/transacciones/{notif['id']}", json={"categoria_id": "digitales",
                                                         "aprender": False})
    from datetime import date

    from app.api.deps import _conexiones
    from app.dominio.registro import Alta, registrar

    con = next(iter(_conexiones.values()))
    banco = registrar(con, Alta(tipo="gasto", monto_centavos=34319, moneda="DOP",
                                fecha=date(2026, 12, 7), comercio="PAYPAL DEEPSEERWEA",
                                fuente="popular", id_externo="gmail:y"))
    assert banco.duplicado_de is None
    filas = cliente.get("/transacciones").json()
    assert [f["id"] for f in filas] == [banco.id]
    assert filas[0]["categoria_id"] == "digitales"
    todas = cliente.get("/transacciones", params={"incluir_duplicados": True}).json()
    assert next(f for f in todas if f["id"] == notif["id"])["duplicado_de"] == banco.id


SUBIDA = "token-de-subida"


@pytest.fixture
def cliente_apk(tmp_path):
    from app.api import deps
    from app.auth import hash_token
    from app.config import Settings, get_settings
    from tests.conftest import TOKEN

    settings = Settings(
        db_path=str(tmp_path / "p.db"), api_token_sha256=hash_token(TOKEN),
        subida_token_sha256=hash_token(SUBIDA), apk_dir=str(tmp_path / "apk"),
    )
    app.dependency_overrides[get_settings] = lambda: settings
    with TestClient(app, headers={"Authorization": f"Bearer {TOKEN}"}) as c:
        yield c
    app.dependency_overrides.clear()
    deps.cerrar_conexiones()


def subir(c, cuerpo, token=SUBIDA, code="7"):
    return c.put("/app/apk", content=cuerpo, headers={
        "Authorization": f"Bearer {token}", "X-Version-Code": code, "X-Version-Name": "0.1.7",
    })


def test_actualizacion_flujo(cliente_apk):
    import hashlib

    assert cliente_apk.get("/app/version").status_code == 404
    apk = b"PK\x03\x04" + b"x" * 5000
    # El token de la app no sirve para subir, y el de subida no sirve para leer
    assert subir(cliente_apk, apk, token="token-de-prueba").status_code == 401
    assert cliente_apk.get("/app/version", headers={"Authorization": f"Bearer {SUBIDA}"}).status_code == 401
    assert subir(cliente_apk, b"no es apk").status_code == 400
    r = subir(cliente_apk, apk)
    assert r.status_code == 200, r.text
    v = cliente_apk.get("/app/version").json()
    assert v == {"version_code": 7, "version_name": "0.1.7",
                 "sha256": hashlib.sha256(apk).hexdigest(), "tamano": len(apk)}
    b = cliente_apk.get("/app/apk")
    assert b.content == apk
    assert b.headers["content-type"] == "application/vnd.android.package-archive"
