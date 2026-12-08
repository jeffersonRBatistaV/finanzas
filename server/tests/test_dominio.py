from datetime import date

import pytest

from app.dominio.categorizar import Regla, categorizar, coincide
from app.dominio.duplicados import Candidato, es_duplicado
from app.dominio.quincena import quincena_de
from app.dominio.texto import normalizar


class TestQuincena:
    @pytest.mark.parametrize(
        ("dia", "inicio", "fin"),
        [
            (date(2026, 12, 7), date(2026, 11, 30), date(2026, 12, 14)),
            (date(2026, 12, 14), date(2026, 11, 30), date(2026, 12, 14)),
            (date(2026, 12, 15), date(2026, 12, 15), date(2026, 12, 29)),
            (date(2026, 12, 29), date(2026, 12, 15), date(2026, 12, 29)),
            (date(2026, 12, 30), date(2026, 12, 30), date(2027, 1, 14)),
            (date(2026, 12, 31), date(2026, 12, 30), date(2027, 1, 14)),
            (date(2027, 1, 3), date(2026, 12, 30), date(2027, 1, 14)),
            # Febrero: el segundo cobro cae el último día
            (date(2027, 2, 27), date(2027, 2, 15), date(2027, 2, 27)),
            (date(2027, 2, 28), date(2027, 2, 28), date(2027, 3, 14)),
            (date(2028, 2, 29), date(2028, 2, 29), date(2028, 3, 14)),
            (date(2027, 3, 1), date(2027, 2, 28), date(2027, 3, 14)),
        ],
    )
    def test_limites(self, dia, inicio, fin):
        q = quincena_de(dia)
        assert (q.inicio, q.fin) == (inicio, fin)
        assert q.contiene(dia)

    def test_siguiente_es_contigua(self):
        q = quincena_de(date(2026, 1, 1))
        for _ in range(60):
            s = q.siguiente()
            assert (s.inicio - q.fin).days == 1
            q = s

    def test_dia_cobro(self):
        assert quincena_de(date(2026, 12, 20)).dia_cobro == 15
        assert quincena_de(date(2026, 12, 5)).dia_cobro == 30


REGLAS = [
    Regla("SHELL", "combustible"),
    Regla("ISL", "combustible"),
    Regla("UBER EATS", "comida"),
    Regla("UBER TRIP", "transporte"),
    Regla("DEEPSEE", "digitales"),
    Regla("OLE", "compras"),
]


class TestCategorizar:
    @pytest.mark.parametrize(
        ("comercio", "categoria"),
        [
            ("ESTACION SHELL NACO", "combustible"),
            ("ISLA VERON", "combustible"),
            ("UBER*EATS", "comida"),
            ("UBER *TRIP HELP.UBER.COM", "transporte"),
            ("PAYPAL *DEEPSEERWEA", "digitales"),
            ("BOLETOS CINE", "otros"),
            ("MISLA SRL", "otros"),
            ("", "otros"),
        ],
    )
    def test_reglas(self, comercio, categoria):
        assert categorizar(comercio, REGLAS) == categoria

    def test_alias(self):
        assert categorizar("Hangzhou DeepSeek Ar", [Regla("DEEPSEERWEA", "digitales")],
                           alias="PAYPAL *DEEPSEERWEA") == "digitales"

    def test_gana_la_mas_larga(self):
        reglas = [Regla("UBER", "transporte"), Regla("UBER EATS", "comida")]
        assert categorizar("UBER EATS SD", reglas) == "comida"

    def test_coincide_inicio_de_palabra(self):
        assert coincide("ole", normalizar("Olé Supermercado"))
        assert not coincide("ole", normalizar("Petróleo"))


def cand(id_, monto, fecha, comercio, fuente, alias="", moneda="DOP"):
    return Candidato(id_, monto, moneda, fecha, comercio, alias, fuente)


class TestDuplicados:
    def test_paypal_correo_contra_banco(self):
        banco = cand("a", 34319, date(2026, 12, 7), "PAYPAL DEEPSEERWEA", "popular")
        pp = cand("b", 34319, date(2026, 12, 7), "Hangzhou DeepSeek Ar", "paypal_correo",
                  alias="PAYPAL *DEEPSEERWEA")
        assert es_duplicado(pp, banco)
        assert es_duplicado(banco, pp)

    def test_notificacion_sin_alias_contra_banco_paypal(self):
        banco = cand("a", 34319, date(2026, 12, 7), "PAYPAL DEEPSEERWEA", "popular")
        notif = cand("c", 34319, date(2026, 12, 8), "Hangzhou DeepSeek", "paypal_notif")
        assert es_duplicado(notif, banco)

    def test_mismo_banco_mismo_monto_no_es_duplicado(self):
        a = cand("a", 50000, date(2026, 12, 7), "SHELL NACO", "popular")
        b = cand("b", 50000, date(2026, 12, 7), "SHELL NACO", "popular")
        assert not es_duplicado(b, a)

    def test_monto_distinto(self):
        a = cand("a", 50000, date(2026, 12, 7), "SHELL", "popular")
        b = cand("b", 50001, date(2026, 12, 7), "SHELL", "manual")
        assert not es_duplicado(b, a)

    def test_fecha_lejana(self):
        a = cand("a", 50000, date(2026, 12, 7), "SHELL", "popular")
        b = cand("b", 50000, date(2026, 12, 10), "SHELL", "manual")
        assert not es_duplicado(b, a)

    def test_manual_parecido_al_banco(self):
        a = cand("a", 50000, date(2026, 12, 7), "ESTACION SHELL NACO", "popular")
        b = cand("b", 50000, date(2026, 12, 7), "Shell", "manual")
        assert es_duplicado(b, a)

    def test_comercios_distintos(self):
        a = cand("a", 50000, date(2026, 12, 7), "SIRENA MEGACENTRO", "popular")
        b = cand("b", 50000, date(2026, 12, 7), "Farmacia Carol", "manual")
        assert not es_duplicado(b, a)


class TestDuplicadosEnDolares:
    def test_notificacion_usd_contra_banco_dop(self):
        banco = cand("a", 34319, date(2026, 12, 7), "PAYPAL DEEPSEERWEA", "popular")
        notif = cand("c", 530, date(2026, 12, 7), "Hangzhou DeepSeek", "paypal_notif", moneda="USD")
        assert es_duplicado(notif, banco, tasa=62)
        assert es_duplicado(banco, notif, tasa=62)

    def test_usd_lejos_del_monto(self):
        banco = cand("a", 60000, date(2026, 12, 7), "PAYPAL DEEPSEERWEA", "popular")
        notif = cand("c", 530, date(2026, 12, 7), "Hangzhou DeepSeek", "paypal_notif", moneda="USD")
        assert not es_duplicado(notif, banco, tasa=62)

    def test_usd_sin_paypal_no_cruza(self):
        banco = cand("a", 124000, date(2026, 11, 30), "ANTHROPIC CLAUDE SUB", "popular")
        manual = cand("b", 2000, date(2026, 11, 30), "Claude", "manual", moneda="USD")
        assert not es_duplicado(manual, banco, tasa=62)
