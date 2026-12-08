from datetime import date
from pathlib import Path

import pytest

from app.parsers import aviso_tarjeta, paypal, popular
from app.parsers.comun import ErrorDeParser, a_centavos, fecha_texto_es

FIXTURES = Path(__file__).parent / "fixtures"


def leer(nombre: str) -> str:
    return (FIXTURES / nombre).read_text(encoding="utf-8")


class TestPopular:
    def test_aprobada_html(self):
        m = popular.parsear(leer("popular_aprobada.html"))
        assert m.monto_centavos == 50330
        assert m.moneda == "DOP"
        assert m.fecha == date(2026, 12, 1)
        assert m.comercio == "MIGUELINA PANAD REPOST BO"
        assert m.aprobada
        assert m.tarjeta == "VISA DEBITO CLASICA 0000"
        assert not m.es_credito

    def test_comercio_partido_en_dos_lineas(self):
        m = popular.parsear(leer("popular_paypal.txt"))
        assert m.comercio == "PAYPAL DEEPSEERWEA"
        assert m.monto_centavos == 34319

    def test_declinada_en_dolares_sin_columna_moneda(self):
        m = popular.parsear(leer("popular_declinada_usd.txt"))
        assert m.moneda == "USD"
        assert m.monto_centavos == 2000
        assert m.estatus == "Declinada"
        assert not m.aprobada

    def test_tarjeta_con_estatus(self):
        m = popular.parsear(leer("popular_tarjeta_con_estatus.txt"))
        assert m.estatus == "Tarjeta con estatus"
        assert m.comercio == "PedidosYa Plus"
        assert not m.aprobada

    def test_credito(self):
        m = popular.parsear(leer("popular_credito_sintetico.txt"))
        assert m.es_credito
        assert m.monto_centavos == 125000

    def test_asunto_con_y_sin_acento(self):
        assert popular.es_aviso_consumo("notificaciones@popularenlinea.com", "Notificación de Consumo")
        assert popular.es_aviso_consumo("Banco <notificaciones@popularenlinea.com>", "Notificacion de Consumo")
        assert not popular.es_aviso_consumo("notificaciones@popularenlinea.com", "Depósito por ATM")

    def test_formato_desconocido(self):
        with pytest.raises(ErrorDeParser):
            popular.parsear("Hola, este correo no tiene transacción.")


class TestPaypal:
    def test_recibo(self):
        asunto = "Recibo de su pago a Hangzhou DeepSeek Ar..."
        assert paypal.es_recibo("service@intl.paypal.com", asunto)
        m = paypal.parsear(asunto, leer("paypal_recibo.txt"))
        assert m.monto_centavos == 34319
        assert m.moneda == "DOP"
        assert m.fecha == date(2026, 12, 7)
        assert m.comercio == "Hangzhou DeepSeek Ar"
        assert m.alias == "PAYPAL *DEEPSEERWEA"
        assert m.id_externo == "paypal:0AB000000CD0000000"
        assert m.tarjeta == "Visa-0000"
        assert m.extra["monto_original"] == "5.30 USD"


class TestAvisoTarjeta:
    def test_aviso(self):
        assert aviso_tarjeta.es_aviso(
            "popularteinforma@popularenlinea.com",
            "Se aproxima tu fecha límite de pago de tu tarjeta de crédito",
        )
        c = aviso_tarjeta.parsear(leer("aviso_tarjeta.txt"))
        assert c.balance_centavos == 6269035
        assert c.fecha_limite == date(2026, 11, 24)
        assert c.tarjeta == "MC GNIAL 0000"

    def test_publicidad_no_es_aviso(self):
        assert not aviso_tarjeta.es_aviso(
            "popularteinforma@popularenlinea.com", "¡Aprovecha hasta 80% de ahorro! - Publicidad"
        )


@pytest.mark.parametrize(
    ("texto", "esperado"),
    [("1,234.56", 123456), ("5", 500), ("0.5", 50), ("12,000.00", 1200000)],
)
def test_a_centavos(texto, esperado):
    assert a_centavos(texto) == esperado


def test_fecha_texto_es():
    assert fecha_texto_es("7 dic 2026") == date(2026, 12, 7)
    assert fecha_texto_es("15 de septiembre de 2026") == date(2026, 9, 15)
