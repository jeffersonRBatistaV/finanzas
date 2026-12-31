# Despliegue en el VPS

Pensado para un VPS **compartido** con otros sitios (AlmaLinux 9, nginx y certbot ya instalados). No usa Docker: un entorno virtual de Python, un servicio systemd y un archivo propio en `nginx/conf.d`. No toca la configuración de otros sitios.

| Pieza | Valor |
|---|---|
| Código | `/opt/finanzas/server` |
| Usuario del sistema | `finanzas` (sin shell) |
| API | `127.0.0.1:3010`, servicio `finanzas` |
| Lector de Gmail | `finanzas-lector.timer`, cada 5 minutos |
| Base de datos | `/opt/finanzas/server/data/finanzas.db` (SQLite, WAL) |
| Secretos | `/opt/finanzas/server/.env` y `secrets/` (permisos 600/700) |
| Respaldos | `/etc/cron.daily/finanzas-respaldo` → `/root/respaldos-finanzas/` (30 días) |
| Dominio | `finanzas.jeffersonbatista.lat` |

## 1. DNS

En el panel del dominio, crea un registro **A** `finanzas` que apunte a la IP del VPS. Comprueba con `nslookup finanzas.jeffersonbatista.lat`.

## 2. Gmail (en tu PC, una sola vez)

1. En [Google Cloud Console](https://console.cloud.google.com/) crea un proyecto (por ejemplo, `finanzas-personal`).
2. *APIs y servicios → Biblioteca*: activa **Gmail API**.
3. *Pantalla de consentimiento OAuth*: tipo **Externo**, agrega tu correo como **usuario de prueba**. Alcance: `.../auth/gmail.readonly`.
4. *Credenciales → Crear credenciales → ID de cliente OAuth*, tipo **App de escritorio**. Descarga el JSON como `server/secrets/client_secret.json`.
5. Publica la app (*Publicar app* en la pantalla de consentimiento) para que el token no caduque a los 7 días. Como es solo para ti, Google mostrará un aviso de "app no verificada" al autorizar: es normal.
6. Desde `server/`: `python -m app.herramientas gmail`. Se abre el navegador; acepta. Queda `secrets/token.json`.

`secrets/` está en `.gitignore`: nunca se sube.

## 3. Primera instalación en el VPS

```sh
# En el VPS (como soldier, con sudo)
sudo dnf install -y python3.12
sudo useradd --system --home /opt/finanzas --shell /sbin/nologin finanzas
sudo mkdir -p /opt/finanzas/server/data /opt/finanzas/server/secrets
sudo python3.12 -m venv /opt/finanzas/server/.venv
sudo chown -R finanzas:finanzas /opt/finanzas
```

Desde tu PC:

```sh
# Token de la API: guarda el token para la app; el hash va al .env
python -m app.herramientas token

scp -i LLAVE server/secrets/token.json server/secrets/client_secret.json soldier@IP:/tmp/
```

En el VPS:

```sh
sudo mv /tmp/token.json /tmp/client_secret.json /opt/finanzas/server/secrets/
sudo tee /opt/finanzas/server/.env >/dev/null <<'EOF'
FINANZAS_DB_PATH=data/finanzas.db
FINANZAS_API_TOKEN_SHA256=<hash>
FINANZAS_GMAIL_CLIENT_SECRET=secrets/client_secret.json
FINANZAS_GMAIL_TOKEN=secrets/token.json
FINANZAS_GMAIL_DESDE=2026/12/01
EOF
sudo chown -R finanzas:finanzas /opt/finanzas/server
sudo chmod 600 /opt/finanzas/server/.env /opt/finanzas/server/secrets/*
sudo chmod 700 /opt/finanzas/server/secrets
```

Después corre `deploy.sh` (paso 4) una vez, y luego:

```sh
cd /opt/finanzas/server
sudo cp deploy/finanzas.service deploy/finanzas-lector.service deploy/finanzas-lector.timer /etc/systemd/system/
sudo cp deploy/nginx-finanzas.conf /etc/nginx/conf.d/finanzas.conf
sudo install -m 700 deploy/finanzas-respaldo /etc/cron.daily/finanzas-respaldo
sudo systemctl daemon-reload
sudo systemctl enable --now finanzas finanzas-lector.timer
sudo nginx -t && sudo systemctl reload nginx
sudo certbot --nginx -d finanzas.jeffersonbatista.lat
```

## 4. Actualizar

```sh
sh server/deploy/deploy.sh soldier@IP ~/.ssh/LLAVE
```

Sube el código del último commit (`git archive`, que no incluye `.env`, bases ni secretos), instala dependencias, reinicia y comprueba `/salud`.

## 5. Comprobar

```sh
curl https://finanzas.jeffersonbatista.lat/salud
sudo journalctl -u finanzas -n 50
sudo journalctl -u finanzas-lector -n 20
sudo systemctl list-timers finanzas-lector.timer
```

Después de cualquier cambio en nginx, confirma que los demás subdominios siguen respondiendo.

## 6. Actualizaciones de la app

GitHub Actions sube cada APK firmado a `PUT /app/apk` cuando se compila desde `main`, un tag `v*` o un lanzamiento manual (*Actions → Android → Run workflow*). Usa el secreto `ACTUALIZACION_TOKEN`; su hash va en `FINANZAS_SUBIDA_TOKEN_SHA256` del `.env` del VPS. El APK queda en `data/apk/`.

La app consulta `GET /app/version` cada 6 horas (y en *Ajustes → Buscar actualización*), avisa con una notificación, baja el APK, comprueba su SHA-256 y abre el instalador de Android, que pide un toque. El `versionCode` es el número de ejecución de Actions, así que siempre sube.
