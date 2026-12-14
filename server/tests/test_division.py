import json
from datetime import date

from app.dominio.quincena import quincena_de
from app.dominio.resumen import gasto_por_categoria, repartir


def test_repartir():
    partes = json.dumps([{"categoria_id": "compras", "monto_centavos": 40000}])
    assert repartir("comida", 100000, partes) == [("comida", 60000), ("compras", 40000)]
    assert repartir("comida", 100000, "") == [("comida", 100000)]
    # Partes que suman más que el total o mal formadas: todo a la principal
    assert repartir("comida", 1000, partes) == [("comida", 1000)]
    assert repartir(None, 1000, "{malo") == [("otros", 1000)]
    todo = json.dumps([{"categoria_id": "compras", "monto_centavos": 600}, {"categoria_id": "transporte", "monto_centavos": 400}])
    assert repartir("comida", 1000, todo) == [("compras", 600), ("transporte", 400)]


def test_gasto_dividido_cuenta_en_cada_categoria(con):
    con.execute(
        "INSERT INTO transacciones (id, tipo, monto_centavos, fecha, comercio, categoria_id, fuente, actualizado, partes) "
        "VALUES ('d1', 'gasto', 300000, '2026-12-03', 'SIRENA', 'comida', 'popular', 1, ?)",
        (json.dumps([{"categoria_id": "compras", "monto_centavos": 100000}]),),
    )
    t = gasto_por_categoria(con, quincena_de(date(2026, 12, 3)), 60.0)
    assert t["comida"] == 200000 and t["compras"] == 100000


def test_sync_guarda_partes(cliente):
    fila = {"id": "d2", "tipo": "gasto", "monto_centavos": 5000, "fecha": "2026-12-03", "comercio": "X",
            "categoria_id": "comida", "categoria_manual": 1, "fuente": "manual"}
    cliente.post("/sync", json={"cambios": {"transacciones": [fila]}})
    partes = json.dumps([{"categoria_id": "compras", "monto_centavos": 2000}])
    r = cliente.post("/sync", json={"cambios": {"transacciones": [{"id": "d2", "partes": partes}]}}).json()
    assert r["resultados"]["transacciones"][0]["ok"]
    bajada = cliente.get("/sync", params={"desde": 0}).json()
    assert [t["partes"] for t in bajada["cambios"]["transacciones"] if t["id"] == "d2"] == [partes]
