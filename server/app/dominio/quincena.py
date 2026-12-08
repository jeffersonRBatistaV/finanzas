"""Quincenas alineadas con los cobros: empiezan el día 15 y el día 30.

En febrero (o cualquier mes sin día 30) la segunda quincena empieza el último día del mes.
- Quincena A: del 15 al día anterior al 30 (o al último día).
- Quincena B: del 30 (o último día) al 14 del mes siguiente.
"""

from __future__ import annotations

import calendar
from dataclasses import dataclass
from datetime import date, timedelta


@dataclass(frozen=True)
class Quincena:
    inicio: date
    fin: date  # inclusive

    @property
    def dia_cobro(self) -> int:
        """15 o 30: qué cobro financia esta quincena."""
        return 15 if self.inicio.day == 15 else 30

    def contiene(self, d: date) -> bool:
        return self.inicio <= d <= self.fin

    def siguiente(self) -> Quincena:
        return quincena_de(self.fin + timedelta(days=1))


def _dia_segundo_cobro(anio: int, mes: int) -> int:
    return min(30, calendar.monthrange(anio, mes)[1])


def _segundo_cobro(anio: int, mes: int) -> date:
    return date(anio, mes, _dia_segundo_cobro(anio, mes))


def _mes_anterior(anio: int, mes: int) -> tuple[int, int]:
    return (anio - 1, 12) if mes == 1 else (anio, mes - 1)


def _mes_siguiente(anio: int, mes: int) -> tuple[int, int]:
    return (anio + 1, 1) if mes == 12 else (anio, mes + 1)


def quincena_de(d: date) -> Quincena:
    cobro_b = _segundo_cobro(d.year, d.month)
    if d.day < 15:
        a, m = _mes_anterior(d.year, d.month)
        return Quincena(_segundo_cobro(a, m), date(d.year, d.month, 14))
    if d < cobro_b:
        return Quincena(date(d.year, d.month, 15), cobro_b - timedelta(days=1))
    a, m = _mes_siguiente(d.year, d.month)
    return Quincena(cobro_b, date(a, m, 14))
