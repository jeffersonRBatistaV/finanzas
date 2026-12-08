from datetime import date

import pytest

from app import ia
from app.config import Settings
from app.gmail.cliente import Correo
from app.gmail.lector import categorizar_con_ia, procesar

S = Settings(ia_api_key="clave-falsa", ia_max_llamadas_dia=3)
REM = "notificaciones@popularenlinea.com"
CORREO_ENVIADA = (
    "<p>Le informamos los detalles de la transferencia enviada desde su cuenta terminada en 0000:</p>"
    "<table><tr><th>Monto</th><td>Fecha</td><td>Beneficiario</td></tr>"
    "<tr><th>RD 2,500.00</th><td>05/12/2026</td><td>JUAN PEREZ</td></tr></table>"
)


@pytest.fixture
def falsa(monkeypatch):
    llamadas = []

    def chat(con, s, uso, sistema, usuario, max_tokens):
        llamadas.append((uso, usuario))
        con.execute("INSERT INTO uso_ia (creado, uso, tokens_entrada, tokens_salida) VALUES (?,?,?,?)",
                    (ia.ahora_ms(), uso, 100, 10))
        return respuestas.pop(0)

    respuestas: list[dict] = []
    monkeypatch.setattr(ia, "_chat", chat)
    return llamadas, respuestas


def test_correo_desconocido_del_banco_usa_ia(con, falsa):
    llamadas, respuestas = falsa
    respuestas.append({"es_movimiento": True, "tipo": "gasto", "monto": "2,500.00", "moneda": "DOP",
                       "fecha": "2026-12-05", "comercio": "Transferencia a JUAN PEREZ"})
    r = procesar(con, Correo("t1", REM, "Notificaciones Pagos al Instante transferencia enviada", CORREO_ENVIADA), S)
    assert r == "ia: gasto"
    fila = con.execute("SELECT tipo, monto_centavos, fecha, comercio FROM transacciones").fetchone()
    assert tuple(fila) == ("gasto", 250000, "2026-12-05", "Transferencia a JUAN PEREZ")
    assert len(llamadas) == 1


def test_ia_que_inventa_monto_se_descarta(con, falsa):
    _, respuestas = falsa
    respuestas.append({"es_movimiento": True, "tipo": "gasto", "monto": "9999.00", "moneda": "DOP",
                       "fecha": "2026-12-05", "comercio": "X"})
    r = procesar(con, Correo("t2", REM, "Transferencia enviada", CORREO_ENVIADA), S)
    assert r == "ignorado: ia sin movimiento"
    assert con.execute("SELECT COUNT(*) FROM transacciones").fetchone()[0] == 0


def test_sin_clave_ni_publicidad_no_se_llama(con, falsa):
    llamadas, _ = falsa
    assert procesar(con, Correo("t3", REM, "Transferencia enviada", CORREO_ENVIADA)) == "ignorado: no aplica"
    assert procesar(con, Correo("t4", REM, "Gana premios - Publicidad", CORREO_ENVIADA), S) == "ignorado: no aplica"
    assert procesar(con, Correo("t5", "popularteinforma@popularenlinea.com", "Novedades", CORREO_ENVIADA), S) \
        == "ignorado: no aplica"
    assert llamadas == []


def test_categoriza_comercios_una_sola_vez(con, falsa):
    llamadas, respuestas = falsa
    for i, c in enumerate(["LA BODEGUITA DE PEPE", "COMERCIO MISTERIOSO"]):
        con.execute(
            "INSERT INTO transacciones (id, tipo, monto_centavos, fecha, comercio, categoria_id, fuente, actualizado) "
            "VALUES (?,?,?,?,?,?,?,?)", (f"x{i}", "gasto", 1000, "2026-12-01", c, "otros", "popular", 1),
        )
    respuestas.append({"LA BODEGUITA DE PEPE": "comida", "COMERCIO MISTERIOSO": "otros"})
    assert categorizar_con_ia(con, S) == 1
    assert con.execute("SELECT categoria_id FROM transacciones WHERE id='x0'").fetchone()[0] == "comida"
    # Segunda vez: ya se consultaron, no se gasta otra llamada
    assert categorizar_con_ia(con, S) == 0
    assert len(llamadas) == 1


def test_tope_diario(con):
    for _ in range(3):
        con.execute("INSERT INTO uso_ia (creado, uso) VALUES (?, 'x')", (ia.ahora_ms(),))
    with pytest.raises(ia.ErrorIA):
        ia._chat(con, S, "x", "s", "u", 10)


def test_endpoint_uso(cliente):
    r = cliente.get("/ia").json()
    assert r["llamadas_mes"] == 0 and r["activa"] is False


def test_fecha():
    assert date(2026, 12, 5).isoformat() == "2026-12-05"
