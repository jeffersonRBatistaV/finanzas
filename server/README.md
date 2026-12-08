# Servidor

Python 3.11+, FastAPI y SQLite.

```
app/
  main.py          rutas principales y /resumen
  api/             transacciones, catálogo (categorías, reglas, config, ahorro), sync
  dominio/         quincenas, categorización, duplicados, registro y resumen
  parsers/         Banco Popular, recibos de PayPal, aviso de corte de la tarjeta
  gmail/           cliente OAuth (solo lectura) y lector periódico
  herramientas.py  token de API, autorización de Gmail, respaldo
tests/             pytest; fixtures/ tiene correos de ejemplo anonimizados
deploy/            systemd, nginx, respaldo diario y script de despliegue
```

## En local

```sh
python -m venv .venv
.venv/Scripts/activate          # Windows; en Linux: source .venv/bin/activate
pip install -e ".[dev]"
cp .env.example .env
python -m app.herramientas token   # pega el hash en .env
uvicorn app.main:app --reload
```

Abre <http://127.0.0.1:8000/docs>.

## Pruebas

```sh
pytest
ruff check app tests
```

## Agregar una fuente de correo

1. Guarda un correo real en `tests/fixtures/`, **sin datos personales** (nombre, últimos dígitos de tarjetas, IDs).
2. Escribe el parser en `app/parsers/` y sus pruebas.
3. Conéctalo en `app/gmail/lector.py` (`REMITENTES` y `procesar`).
