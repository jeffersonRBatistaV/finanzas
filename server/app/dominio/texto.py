"""Normalización de nombres de comercio para comparar y categorizar."""

import re
import unicodedata

_NO_ALFANUM = re.compile(r"[^A-Z0-9]+")
_PREFIJOS_PASARELA = re.compile(r"^(PAYPAL|PP|DLO|SQ|SP)\s+")


def normalizar(texto: str) -> str:
    """Mayúsculas, sin acentos, con un espacio entre palabras: 'Uber*Eats ' -> 'UBER EATS'."""
    sin_acentos = unicodedata.normalize("NFKD", texto).encode("ascii", "ignore").decode()
    return _NO_ALFANUM.sub(" ", sin_acentos.upper()).strip()


def sin_pasarela(texto_normalizado: str) -> str:
    """Quita prefijos de pasarelas de pago: 'PAYPAL DEEPSEERWEA' -> 'DEEPSEERWEA'."""
    return _PREFIJOS_PASARELA.sub("", texto_normalizado)


def es_paypal(texto: str) -> bool:
    return normalizar(texto).startswith("PAYPAL")
