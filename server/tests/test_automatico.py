from datetime import date

from app.db import completar_semilla, leer_config
from app.dominio.automatico import aporte_automatico, recategorizar_otros


def insertar_tx(con, id_, comercio, cat="otros", manual=0):
    con.execute(
        "INSERT INTO transacciones (id, tipo, monto_centavos, moneda, fecha, comercio, alias, categoria_id, "
        "categoria_manual, fuente, actualizado) VALUES (?,?,?,?,?,?,?,?,?,?,?)",
        (id_, "gasto", 1000, "DOP", "2026-12-01", comercio, "", cat, manual, "manual", 1),
    )


def test_semilla_extra_es_idempotente_y_respeta_borrados(con):
    n = con.execute("SELECT COUNT(*) FROM reglas").fetchone()[0]
    completar_semilla(con)
    assert con.execute("SELECT COUNT(*) FROM reglas").fetchone()[0] == n
    con.execute("UPDATE reglas SET borrado = 1 WHERE patron = 'STARBUCKS'")
    completar_semilla(con)
    assert con.execute("SELECT COUNT(*) FROM reglas WHERE patron = 'STARBUCKS'").fetchone()[0] == 1
    assert leer_config(con)["ahorro_automatico"] == "1"


def test_recategoriza_solo_otros_no_manuales(con):
    insertar_tx(con, "a", "STARBUCKS AGORA")
    insertar_tx(con, "b", "STARBUCKS BLUE MALL", manual=1)
    insertar_tx(con, "c", "COMERCIO RARO")
    assert recategorizar_otros(con) == 1
    cats = dict(con.execute("SELECT id, categoria_id FROM transacciones").fetchall())
    assert cats == {"a": "comida", "b": "otros", "c": "otros"}


def test_aporte_automatico_una_vez_por_mes(con):
    con.execute("UPDATE config SET valor = '2750' WHERE id = 'aporte_ahorro_mensual'")
    con.execute("UPDATE config SET valor = '20000' WHERE id = 'meta_ahorro'")
    assert not aporte_automatico(con, date(2026, 12, 10))  # antes del día 15
    assert aporte_automatico(con, date(2026, 12, 15))
    assert not aporte_automatico(con, date(2026, 12, 20))  # ya está este mes
    # Si lo borras, no vuelve
    con.execute("UPDATE aportes_ahorro SET borrado = 1")
    assert not aporte_automatico(con, date(2026, 12, 21))
    assert aporte_automatico(con, date(2027, 1, 15))
    fila = con.execute("SELECT monto_centavos, nota FROM aportes_ahorro WHERE id = 'auto-2027-01'").fetchone()
    assert fila["monto_centavos"] == 275000


def test_aporte_no_pasa_la_meta(con):
    con.execute("UPDATE config SET valor = '1000' WHERE id = 'meta_ahorro'")
    con.execute("UPDATE config SET valor = '2750' WHERE id = 'aporte_ahorro_mensual'")
    con.execute("INSERT INTO aportes_ahorro (id, fecha, monto_centavos, actualizado) VALUES ('x','2026-11-01',90000,1)")
    assert aporte_automatico(con, date(2026, 12, 15))
    assert con.execute("SELECT monto_centavos FROM aportes_ahorro WHERE id='auto-2026-12'").fetchone()[0] == 10000
    assert not aporte_automatico(con, date(2027, 1, 15))  # meta cumplida
