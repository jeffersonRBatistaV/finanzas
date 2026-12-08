#!/bin/sh
# Despliegue desde tu PC:  sh server/deploy/deploy.sh soldier@IP ~/.ssh/llave
# Sube el código de HEAD (sin .env, base ni secretos), instala dependencias y reinicia.
set -eu
DESTINO=${1:?usuario@servidor}
LLAVE=${2:?ruta de la llave SSH}
RAIZ=$(git rev-parse --show-toplevel)
ARCHIVO=/tmp/finanzas-$(git rev-parse --short HEAD).tar.gz

git -C "$RAIZ" archive --format=tar.gz -o "$ARCHIVO" HEAD server
scp -i "$LLAVE" "$ARCHIVO" "$DESTINO:/tmp/finanzas.tar.gz"
ssh -i "$LLAVE" "$DESTINO" 'set -eu
  sudo tar -xzf /tmp/finanzas.tar.gz -C /opt/finanzas
  cd /opt/finanzas/server
  sudo chown -R finanzas:finanzas /opt/finanzas/server
  sudo -u finanzas .venv/bin/pip install -q --disable-pip-version-check .
  sudo chmod 600 .env
  sudo systemctl restart finanzas
  sleep 2
  curl -fsS http://127.0.0.1:3010/salud
  rm /tmp/finanzas.tar.gz'
rm -f "$ARCHIVO"
