"""Comandos de administración.

  python -m app.herramientas token      Genera un token de API y muestra su hash para el .env
  python -m app.herramientas gmail      Autoriza Gmail (abre el navegador) y guarda el token
  python -m app.herramientas respaldo RUTA   Copia consistente de la base (VACUUM INTO)
  python -m app.herramientas releer AAAA/MM/DD   Vuelve a leer correos omitidos desde esa fecha
"""

from __future__ import annotations

import sys

from app.config import get_settings


def main(args: list[str]) -> int:
    if not args:
        print(__doc__)
        return 1
    s = get_settings()
    if args[0] == "token":
        from app.auth import generar_token

        token, hash_ = generar_token()
        print("Token para la app (guárdalo, no se vuelve a mostrar):")
        print(f"  {token}")
        print("Línea para el .env del servidor:")
        print(f"  FINANZAS_API_TOKEN_SHA256={hash_}")
        return 0
    if args[0] == "gmail":
        from app.gmail.cliente import autorizar_en_local

        autorizar_en_local(s.gmail_client_secret, s.gmail_token)
        print(f"Token de Gmail guardado en {s.gmail_token}")
        return 0
    if args[0] == "respaldo" and len(args) == 2:
        from app.db import conectar

        con = conectar(s.db_path)
        con.execute("VACUUM INTO ?", (args[1],))
        con.close()
        print(f"Respaldo en {args[1]}")
        return 0
    if args[0] == "releer" and len(args) == 2:
        from app.gmail.lector import ejecutar

        print(ejecutar(desde=args[1], releer_omitidos=True))
        return 0
    print(__doc__)
    return 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
