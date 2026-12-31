from datetime import date
from pathlib import Path

from app.dominio.resumen import resumen
from app.gmail.cliente import Correo, extraer_cuerpo
from app.gmail.lector import consulta_gmail, procesar

FIX = Path(__file__).parent / "fixtures"


def correo(id_, remitente, asunto, archivo):
    return Correo(id_, remitente, asunto, (FIX / archivo).read_text(encoding="utf-8"))


def test_banco_y_paypal_cuentan_una_vez(con):
    r1 = procesar(con, correo("g1", "notificaciones@popularenlinea.com",
                              "Notificación de Consumo", "popular_paypal.txt"))
    r2 = procesar(con, correo("g2", "service@intl.paypal.com",
                              "Recibo de su pago a Hangzhou DeepSeek Ar...", "paypal_recibo.txt"))
    assert (r1, r2) == ("registrado", "duplicado")
    filas = con.execute("SELECT * FROM transacciones ORDER BY fuente").fetchall()
    assert len(filas) == 2
    original = next(f for f in filas if f["duplicado_de"] is None)
    assert original["categoria_id"] == "digitales"
    assert original["alias"]  # tomó el nombre del recibo de PayPal

    digitales = next(c for c in resumen(con, date(2026, 12, 7)).categorias if c.id == "digitales")
    assert digitales.gastado == 343.19


def test_declinada_no_se_registra(con):
    r = procesar(con, correo("g3", "notificaciones@popularenlinea.com",
                             "Notificación de Consumo", "popular_declinada_usd.txt"))
    assert r == "ignorado: Declinada"
    assert con.execute("SELECT COUNT(*) FROM transacciones").fetchone()[0] == 0


def test_credito_no_cuenta_como_gasto(con):
    procesar(con, correo("g4", "notificaciones@popularenlinea.com",
                         "Notificación de Consumo", "popular_credito_sintetico.txt"))
    fila = con.execute("SELECT tipo, categoria_id FROM transacciones").fetchone()
    assert fila["tipo"] == "consumo_credito"
    comb = next(c for c in resumen(con, date(2026, 12, 5)).categorias if c.id == "combustible")
    assert comb.gastado == 0


def test_aviso_de_corte(con):
    assert procesar(con, correo("g5", "popularteinforma@popularenlinea.com",
                                "Se aproxima tu fecha límite de pago de tu tarjeta de crédito",
                                "aviso_tarjeta.txt")) == "corte"
    t = resumen(con, date(2026, 11, 22)).tarjeta
    assert t.balance_corte == 62690.35
    assert t.meses_restantes == 6


def _mov(con, id_, tipo, monto, fecha, moneda="DOP"):
    con.execute("INSERT INTO transacciones (id, tipo, monto_centavos, moneda, fecha, comercio, fuente, categoria_id, "
                "actualizado) VALUES (?,?,?,?,?,'X','manual','otros',1)", (id_, tipo, monto, moneda, fecha))


def test_balance_de_tarjeta_con_consumos_y_ajuste(con):
    con.execute("INSERT INTO cortes_tarjeta (id, balance_centavos, fecha_limite, actualizado) "
                "VALUES ('c', 2000000, '2026-12-25', 1)")
    _mov(con, "a", "pago_tarjeta", 1500000, "2026-12-19")  # antes del aviso: ya descontado
    _mov(con, "b", "consumo_credito", 1000000, "2026-12-20")
    _mov(con, "p", "pago_tarjeta", 600000, "2026-12-31")
    assert resumen(con, date(2026, 12, 31)).tarjeta.balance_estimado == 24000
    con.execute("INSERT INTO config (id, valor, actualizado) VALUES ('balance_tarjeta', "
                "'{\"monto_centavos\":3000050,\"fecha\":\"2026-12-31\",\"incluidos\":[\"p\"]}', 1)")
    _mov(con, "d", "consumo_credito", 100, "2027-01-02", "USD")
    t = resumen(con, date(2027, 1, 2)).tarjeta
    assert (t.balance_estimado, t.ajustado) == (30062.5, "2026-12-31")


def test_credito_cuenta_como_gasto_desde_la_fecha(con):
    _mov(con, "v", "consumo_credito", 5000, "2026-12-27")
    _mov(con, "n", "consumo_credito", 7000, "2026-12-28")
    assert resumen(con, date(2026, 12, 28)).gastado_quincena == 70


def test_mismo_correo_dos_veces(con):
    c = correo("g6", "notificaciones@popularenlinea.com", "Notificación de Consumo",
               "popular_aprobada.html")
    procesar(con, c)
    procesar(con, c)
    assert con.execute("SELECT COUNT(*) FROM transacciones").fetchone()[0] == 1


def test_formato_roto(con):
    r = procesar(con, Correo("g7", "notificaciones@popularenlinea.com",
                             "Notificación de Consumo", "texto raro"))
    assert r.startswith("error")


def test_consulta():
    q = consulta_gmail("2026/12/01")
    assert "after:2026/12/01" in q and "service@intl.paypal.com" in q


def test_extraer_cuerpo_prefiere_html():
    import base64

    def b64(s):
        return base64.urlsafe_b64encode(s.encode()).decode().rstrip("=")

    payload = {"mimeType": "multipart/alternative", "parts": [
        {"mimeType": "text/plain", "body": {"data": b64("plano")}},
        {"mimeType": "text/html", "body": {"data": b64("<p>html</p>")}},
    ]}
    assert extraer_cuerpo(payload) == "<p>html</p>"
