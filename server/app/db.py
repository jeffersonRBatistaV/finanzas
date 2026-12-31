"""Base de datos SQLite: conexión, migraciones y datos iniciales.

Los montos se guardan en centavos (enteros) para no perder precisión.
Cada tabla sincronizable tiene `id` (UUID en texto), `actualizado` (milisegundos
desde época, hora del servidor) y `borrado` (borrado lógico).
"""

from __future__ import annotations

import sqlite3
import time
import uuid
from collections.abc import Iterator
from contextlib import contextmanager
from pathlib import Path

TABLAS_SYNC = ("categorias", "reglas", "transacciones", "cortes_tarjeta", "aportes_ahorro", "config", "metas")


def ahora_ms() -> int:
    return int(time.time() * 1000)


def nuevo_id() -> str:
    return str(uuid.uuid4())


MIGRACIONES: list[str] = [
    # v1: esquema inicial
    """
    CREATE TABLE categorias (
        id TEXT PRIMARY KEY,
        nombre TEXT NOT NULL,
        tope_centavos INTEGER,            -- tope por quincena; NULL = sin tope
        orden INTEGER NOT NULL DEFAULT 0,
        actualizado INTEGER NOT NULL,
        borrado INTEGER NOT NULL DEFAULT 0
    );
    CREATE TABLE reglas (
        id TEXT PRIMARY KEY,
        patron TEXT NOT NULL,             -- texto normalizado que debe aparecer en el comercio
        categoria_id TEXT NOT NULL REFERENCES categorias(id),
        actualizado INTEGER NOT NULL,
        borrado INTEGER NOT NULL DEFAULT 0
    );
    CREATE TABLE transacciones (
        id TEXT PRIMARY KEY,
        tipo TEXT NOT NULL CHECK (tipo IN ('gasto','reembolso','pago_tarjeta','consumo_credito')),
        monto_centavos INTEGER NOT NULL,
        moneda TEXT NOT NULL DEFAULT 'DOP',
        fecha TEXT NOT NULL,              -- AAAA-MM-DD
        comercio TEXT NOT NULL DEFAULT '',
        alias TEXT NOT NULL DEFAULT '',   -- otro nombre del comercio (p. ej. descriptor PAYPAL *X)
        categoria_id TEXT REFERENCES categorias(id),
        categoria_manual INTEGER NOT NULL DEFAULT 0,
        fuente TEXT NOT NULL CHECK (fuente IN ('popular','paypal_correo','paypal_notif','manual')),
        id_externo TEXT UNIQUE,
        tarjeta TEXT NOT NULL DEFAULT '',
        duplicado_de TEXT REFERENCES transacciones(id),
        nota TEXT NOT NULL DEFAULT '',
        actualizado INTEGER NOT NULL,
        borrado INTEGER NOT NULL DEFAULT 0
    );
    CREATE INDEX ix_transacciones_fecha ON transacciones(fecha);
    CREATE INDEX ix_transacciones_actualizado ON transacciones(actualizado);
    CREATE TABLE cortes_tarjeta (
        id TEXT PRIMARY KEY,
        balance_centavos INTEGER NOT NULL,
        fecha_limite TEXT NOT NULL UNIQUE,
        tarjeta TEXT NOT NULL DEFAULT '',
        id_externo TEXT UNIQUE,
        actualizado INTEGER NOT NULL,
        borrado INTEGER NOT NULL DEFAULT 0
    );
    CREATE TABLE aportes_ahorro (
        id TEXT PRIMARY KEY,
        fecha TEXT NOT NULL,
        monto_centavos INTEGER NOT NULL,
        nota TEXT NOT NULL DEFAULT '',
        actualizado INTEGER NOT NULL,
        borrado INTEGER NOT NULL DEFAULT 0
    );
    CREATE TABLE config (
        id TEXT PRIMARY KEY,              -- la clave
        valor TEXT NOT NULL,
        actualizado INTEGER NOT NULL,
        borrado INTEGER NOT NULL DEFAULT 0
    );
    CREATE TABLE correos_procesados (
        gmail_id TEXT PRIMARY KEY,
        resultado TEXT NOT NULL,
        procesado_en INTEGER NOT NULL
    );
    """,
]


def _ddl_transacciones_v2() -> str:
    v1 = MIGRACIONES[0]
    inicio = v1.index("CREATE TABLE transacciones (")
    fin = v1.index(");", inicio) + 2
    ddl = v1[inicio:fin].replace("CREATE TABLE transacciones (", "CREATE TABLE transacciones_v2 (")
    return ddl.replace(
        "CHECK (tipo IN ('gasto','reembolso','pago_tarjeta','consumo_credito'))",
        "CHECK (tipo IN ('gasto','reembolso','pago_tarjeta','consumo_credito','ingreso'))",
    )


# v2: tipo 'ingreso' (dinero que entra fuera del salario: depósitos, transferencias recibidas)
MIGRACIONES.append(
    _ddl_transacciones_v2()
    + """
    INSERT INTO transacciones_v2 SELECT * FROM transacciones;
    DROP TABLE transacciones;
    ALTER TABLE transacciones_v2 RENAME TO transacciones;
    CREATE INDEX ix_transacciones_fecha ON transacciones(fecha);
    CREATE INDEX ix_transacciones_actualizado ON transacciones(actualizado);
    """
)

# v3: registro de uso de la IA y comercios ya consultados (cada uno se pregunta una sola vez)
MIGRACIONES.append(
    """
    CREATE TABLE uso_ia (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        creado INTEGER NOT NULL,
        uso TEXT NOT NULL,
        tokens_entrada INTEGER NOT NULL DEFAULT 0,
        tokens_salida INTEGER NOT NULL DEFAULT 0
    );
    CREATE TABLE ia_comercios (
        clave TEXT PRIMARY KEY,
        categoria_id TEXT NOT NULL,
        creado INTEGER NOT NULL
    );
    """
)

# v4: varias metas de ahorro. La existente pasa a ser la meta 'emergencia'.
MIGRACIONES.append(
    """
    CREATE TABLE metas (
        id TEXT PRIMARY KEY,
        nombre TEXT NOT NULL,
        meta_centavos INTEGER NOT NULL,
        aporte_mensual_centavos INTEGER NOT NULL DEFAULT 0,
        orden INTEGER NOT NULL DEFAULT 0,
        actualizado INTEGER NOT NULL,
        borrado INTEGER NOT NULL DEFAULT 0
    );
    ALTER TABLE aportes_ahorro ADD COLUMN meta_id TEXT NOT NULL DEFAULT 'emergencia';
    INSERT INTO metas (id, nombre, meta_centavos, aporte_mensual_centavos, orden, actualizado)
    VALUES (
        'emergencia', 'Fondo de emergencia',
        COALESCE((SELECT CAST(ROUND(CAST(valor AS REAL) * 100) AS INTEGER) FROM config WHERE id = 'meta_ahorro'), 2000000),
        COALESCE((SELECT CAST(ROUND(CAST(valor AS REAL) * 100) AS INTEGER) FROM config WHERE id = 'aporte_ahorro_mensual'), 275000),
        0, CAST(strftime('%s', 'now') AS INTEGER) * 1000
    );
    """
)

# v5: gasto dividido en varias categorías. JSON [{"categoria_id": "...", "monto_centavos": N}];
# lo que no se reparte queda en la categoría principal.
MIGRACIONES.append("ALTER TABLE transacciones ADD COLUMN partes TEXT NOT NULL DEFAULT '';")

# Categorías y reglas iniciales (sección 5 del plan). Topes en pesos por quincena.
CATEGORIAS_INICIALES: list[tuple[str, str, int | None, list[str]]] = [
    ("combustible", "Combustible", 4750,
     ["ESSO", "SHELL", "CREDIGAS", "SUNIX", "TEXACO", "ISL","ESTACION DE SERVICIO", "GASOLINERA"]),
    ("comida", "Comida y delivery", 1500,
     ["UBER EATS", "UBEREATS", "PEDIDOSYA", "LITTLE CAESARS", "RESTAURANT", "PANAD", "PIZZA",
      "BURGER", "KFC", "MCDONALD", "CAFE"]),
    ("transporte", "Transporte", 500, ["UBER TRIP", "UBER RIDES", "DLO UBER", "UBER BV"]),
    ("compras", "Compras", 5000,
     ["SUPERMERCADO", "SIRENA", "BRAVO", "NACIONAL", "JUMBO", "PLAZA LAMA", "OLE", "CARREFOUR"]),
    ("digitales", "Servicios digitales", 500,
     ["NAMECHEAP", "DEEPSEE", "DEEPSEEK", "ANTHROPIC", "GOOGLE", "NETFLIX", "SPOTIFY"]),
    ("vehiculo", "Vehículo", None, ["VIAMAR", "TALLER", "AUTO PARTS", "REPUESTOS"]),
    ("otros", "Otros", 1000, []),
]

# Comercios frecuentes en RD que se añaden aunque la base ya exista (sin pisar reglas tuyas).
REGLAS_EXTRA: dict[str, list[str]] = {
    "combustible": ["PETRO", "GULF", "TOTALENERGIES", "V ENERGY"],
    "comida": [
        "RESTAURANTE", "CAFETERIA", "COMEDOR", "EMPANADA", "POLLO", "PICA POLLO", "HELADO", "HELADERIA",
        "DOMINO", "WENDY", "TACO BELL", "POPEYES", "STARBUCKS", "PAPA JOHN", "SBARRO", "SUSHI", "GRILL",
        "VENDI", "SNACK", "BURGER KING", "CHEF PEPPER", "JUAN VALDEZ", "DUNKIN", "PANADERIA",
        "REPOSTERIA", "FRITURA", "CHIMI", "TUREY", "RAPPI", "HUGO",
    ],
    "transporte": ["INDRIVE", "DIDI", "PEAJE", "PASO RAPIDO", "PARQUEO", "PARKING", "METRO", "TELEFERICO"],
    "compras": [
        "PRICESMART", "LA SIRENA", "SUPERMERCADOS", "COLMADO", "FARMACIA", "FARMACIAS", "CCN", "IKEA",
        "AMAZON", "TEMU", "SHEIN", "ALIEXPRESS", "FERRETERIA", "MERCA", "CARREFOUR",
    ],
    "digitales": [
        "OPENAI", "CHATGPT", "APPLE COM", "ICLOUD", "MICROSOFT", "GITHUB", "YOUTUBE", "DISNEY", "HBO",
        "PRIME VIDEO", "CLAUDE", "CANVA", "ADOBE", "DROPBOX", "STEAM", "PLAYSTATION", "XBOX", "NOTION",
        "CURSOR", "CLARO", "ALTICE",
    ],
    "vehiculo": ["SERVICENTRO", "LUBRI", "LUBRICENTRO", "GOMERA", "CAR WASH", "AUTOLAVADO", "AUTOZONE"],
}

CONFIG_INICIAL: dict[str, str] = {
    # Ingresos y apartados reales se ponen en el servidor con PUT /config (cifras personales fuera del repo).
    "ingreso_quincena_15": "0",          # lo que entra el día 15 (pesos)
    "ingreso_quincena_30": "0",          # lo que entra el día 30
    "apartado_quincena_15": "0",         # p. ej. pago de la tarjeta + ahorro
    "apartado_quincena_30": "0",         # p. ej. internet
    "pago_tarjeta_mensual": "12000",
    "meta_ahorro": "20000",
    "aporte_ahorro_mensual": "2750",
    "tasa_usd_dop": "62",                # para consumos en US$ sin monto en pesos
    "ahorro_automatico": "1",            # registra solo el aporte mensual al ahorro
    "dia_aporte_ahorro": "15",           # día del mes en que se registra
}


def conectar(ruta: str) -> sqlite3.Connection:
    if ruta != ":memory:":
        Path(ruta).parent.mkdir(parents=True, exist_ok=True)
    con = sqlite3.connect(ruta, check_same_thread=False, isolation_level=None)
    con.row_factory = sqlite3.Row
    con.execute("PRAGMA foreign_keys = ON")
    con.execute("PRAGMA busy_timeout = 5000")
    if ruta != ":memory:":
        con.execute("PRAGMA journal_mode = WAL")
    return con


@contextmanager
def transaccion(con: sqlite3.Connection) -> Iterator[sqlite3.Connection]:
    con.execute("BEGIN IMMEDIATE")
    try:
        yield con
    except BaseException:
        con.execute("ROLLBACK")
        raise
    con.execute("COMMIT")


def migrar(con: sqlite3.Connection) -> None:
    version = con.execute("PRAGMA user_version").fetchone()[0]
    # Reconstruir tablas exige desactivar las llaves foráneas (fuera de la transacción)
    con.execute("PRAGMA foreign_keys = OFF")
    try:
        for i, sql in enumerate(MIGRACIONES[version:], start=version + 1):
            with transaccion(con):
                for sentencia in _sentencias(sql):
                    con.execute(sentencia)
                con.execute(f"PRAGMA user_version = {i}")
    finally:
        con.execute("PRAGMA foreign_keys = ON")
    if version == 0:
        sembrar(con)
    completar_semilla(con)


def completar_semilla(con: sqlite3.Connection) -> None:
    """Añade reglas y claves de configuración nuevas. Idempotente y respeta lo que borraste:
    un patrón que ya existe (aunque esté borrado) no se vuelve a crear."""
    existentes = {f[0] for f in con.execute("SELECT patron FROM reglas").fetchall()}
    claves = {f[0] for f in con.execute("SELECT id FROM config").fetchall()}
    categorias = {f[0] for f in con.execute("SELECT id FROM categorias").fetchall()}
    faltan = [(p, c) for c, ps in REGLAS_EXTRA.items() if c in categorias for p in ps if p not in existentes]
    faltan_cfg = [(k, v) for k, v in CONFIG_INICIAL.items() if k not in claves]
    if not faltan and not faltan_cfg:
        return
    t = ahora_ms()
    with transaccion(con):
        for patron, cid in faltan:
            con.execute(
                "INSERT INTO reglas (id, patron, categoria_id, actualizado) VALUES (?,?,?,?)",
                (nuevo_id(), patron, cid, t),
            )
        for clave, valor in faltan_cfg:
            con.execute("INSERT OR IGNORE INTO config (id, valor, actualizado) VALUES (?,?,?)", (clave, valor, t))


def _sentencias(sql: str) -> list[str]:
    """Separa un script en sentencias. Quita comentarios '--' (pueden llevar ';')."""
    sin_comentarios = "\n".join(linea.split("--", 1)[0] for linea in sql.splitlines())
    return [s.strip() for s in sin_comentarios.split(";") if s.strip()]


def sembrar(con: sqlite3.Connection) -> None:
    t = ahora_ms()
    with transaccion(con):
        for orden, (cid, nombre, tope, patrones) in enumerate(CATEGORIAS_INICIALES):
            con.execute(
                "INSERT OR IGNORE INTO categorias (id, nombre, tope_centavos, orden, actualizado) "
                "VALUES (?,?,?,?,?)",
                (cid, nombre, tope * 100 if tope is not None else None, orden, t),
            )
            for patron in patrones:
                con.execute(
                    "INSERT INTO reglas (id, patron, categoria_id, actualizado) VALUES (?,?,?,?)",
                    (nuevo_id(), patron, cid, t),
                )
        for clave, valor in CONFIG_INICIAL.items():
            con.execute(
                "INSERT OR IGNORE INTO config (id, valor, actualizado) VALUES (?,?,?)",
                (clave, valor, t),
            )


def leer_config(con: sqlite3.Connection) -> dict[str, str]:
    filas = con.execute("SELECT id, valor FROM config WHERE borrado = 0").fetchall()
    datos = dict(CONFIG_INICIAL)
    datos.update({f["id"]: f["valor"] for f in filas})
    return datos
