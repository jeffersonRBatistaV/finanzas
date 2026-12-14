from datetime import date
from pathlib import Path

from app.db import MIGRACIONES, _sentencias, conectar, migrar
from app.dominio.resumen import resumen
from app.gmail.cliente import Correo
from app.gmail.lector import procesar
from app.parsers import popular

FIX = Path(__file__).parent / "fixtures"
REM = "notificaciones@popularenlinea.com"


def test_parsea_deposito_atm():
    m = popular.parsear_ingreso("Depósito por ATM", (FIX / "popular_deposito_atm.html").read_text(encoding="utf-8"))
    assert m.monto_centavos == 1_100_000
    assert m.fecha == date(2026, 11, 30)
    assert m.es_ingreso
    assert m.comercio == "Depósito · BANCO POPULAR OF.OLE LOS SANT"


def test_parsea_transferencia_recibida():
    m = popular.parsear_ingreso(
        "Notificación transf recibida via app e IB",
        (FIX / "popular_transferencia_recibida.html").read_text(encoding="utf-8"),
    )
    assert m.monto_centavos == 185_000
    assert m.fecha == date(2026, 8, 6)
    assert m.comercio == "Transferencia recibida · APP POPULAR"


def test_asuntos():
    assert popular.es_aviso_ingreso(REM, "Depósito por ATM")
    assert popular.es_aviso_ingreso(REM, "Notificación transf recibida via app e IB")
    assert not popular.es_aviso_ingreso(REM, "Notificaciones Pagos al Instante transferencia enviada")
    assert not popular.es_aviso_ingreso(REM, "Notificación de Consumo")


def test_ingreso_suma_al_disponible(con):
    correo = Correo("g1", REM, "Depósito por ATM", (FIX / "popular_deposito_atm.html").read_text(encoding="utf-8"))
    assert procesar(con, correo) == "ingreso"
    assert procesar(con, correo) == "ingreso"  # idempotente
    fila = con.execute("SELECT tipo, categoria_id, monto_centavos FROM transacciones").fetchall()
    assert len(fila) == 1 and fila[0]["tipo"] == "ingreso" and fila[0]["categoria_id"] is None
    r = resumen(con, date(2026, 12, 7))
    assert r.ingresos_extra == 11000
    assert r.disponible == 11000
    assert r.gastado_quincena == 0


def test_migracion_v1_a_v2_conserva_datos(tmp_path):
    con = conectar(str(tmp_path / "v1.db"))
    for sentencia in _sentencias(MIGRACIONES[0]):
        con.execute(sentencia)
    con.execute("PRAGMA user_version = 1")
    con.execute("INSERT INTO categorias (id, nombre, actualizado) VALUES ('otros','Otros',1)")
    con.execute(
        "INSERT INTO transacciones (id, tipo, monto_centavos, fecha, fuente, categoria_id, actualizado) "
        "VALUES ('a','gasto',100,'2026-12-01','manual','otros',1)"
    )
    migrar(con)
    assert con.execute("PRAGMA user_version").fetchone()[0] == len(MIGRACIONES)
    assert con.execute("SELECT monto_centavos FROM transacciones WHERE id='a'").fetchone()[0] == 100
    con.execute(
        "INSERT INTO transacciones (id, tipo, monto_centavos, fecha, fuente, actualizado) "
        "VALUES ('b','ingreso',500,'2026-12-01','manual',2)"
    )
    assert con.execute("PRAGMA foreign_keys").fetchone()[0] == 1
    con.close()
