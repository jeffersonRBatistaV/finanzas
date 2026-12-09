#!/bin/sh
# Prueba de humo en un emulador: instala el APK de release, recorre las pantallas,
# toma capturas y falla si la app se cierra. Uso: sh prueba.sh finanzas.apk capturas/ [anterior.apk]
# Con un APK anterior, primero lo instala y lo abre (crea la base de datos vieja) y luego
# actualiza encima: así se prueban las migraciones de Room como en el teléfono.
set -eu
APK=$1
OUT=$2
ANTERIOR=${3:-}
PKG=com.jeffersonbatista.finanzas
mkdir -p "$OUT"

captura() { adb exec-out screencap -p > "$OUT/$1.png"; }

tocar_texto() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null
  adb pull /sdcard/ui.xml "$OUT/ui.xml" >/dev/null
  coords=$(python3 - "$OUT/ui.xml" "$1" <<'PY'
import re, sys
xml = open(sys.argv[1], encoding="utf-8").read()
for m in re.finditer(r'<node[^>]*>', xml):
    n = m.group(0)
    if sys.argv[2] in n:
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if b:
            x1, y1, x2, y2 = map(int, b.groups())
            print((x1 + x2) // 2, (y1 + y2) // 2)
            break
PY
)
  [ -n "$coords" ] || { echo "No encontré '$1' en pantalla"; return 1; }
  adb shell input tap $coords
}

sigue_viva() {
  adb shell pidof $PKG >/dev/null || {
    echo "La app se cerró ($1)"
    adb logcat -d -b crash
    echo "--- log de la app ---"
    adb logcat -d -t 400 | grep -E "finanzas|AndroidRuntime|FATAL|Room|SQLite|ActivityManager|ANR|Process " | tail -80
    exit 1
  }
}

ir() {
  adb shell am start -W -n $PKG/.MainActivity --es destino "$1" >/dev/null
  sleep 3
  sigue_viva "$1"
  captura "$2"
}

if [ -n "$ANTERIOR" ] && [ -f "$ANTERIOR" ]; then
  echo "Instalando la versión anterior"
  adb install -r "$ANTERIOR"
  adb shell am start -W -n $PKG/.MainActivity >/dev/null
  sleep 8
  sigue_viva "versión anterior"
  adb shell am force-stop $PKG
  echo "Actualizando encima"
fi
adb install -r "$APK"
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null || true
adb logcat -c

adb shell am start -W -n $PKG/.MainActivity >/dev/null
sleep 6
sigue_viva "arranque"
captura 01-bienvenida
TAM=$(adb shell wm size | tail -1 | sed 's/.*: //')
ANCHO=${TAM%x*}
ALTO=${TAM#*x}
for _ in 1 2 3 4; do adb shell input swipe $((ANCHO / 2)) $((ALTO * 4 / 5)) $((ANCHO / 2)) $((ALTO / 5)) 300; sleep 1; done
captura 01b-bienvenida-abajo
tocar_texto "Ahora no"
sleep 3
sigue_viva "panel"
captura 02-panel

ir movimientos 03-movimientos
ir analisis 04-analisis
ir plan 05-plan
ir ajustes 06-ajustes
ir anotar 07-anotar
adb shell input keyevent KEYCODE_BACK
sleep 1

# Modo privado (ojo de la barra superior)
tocar_texto "Ocultar montos" && sleep 2 && captura 08-privado || true
ir panel 09-panel-privado

# Widget: pide al sistema que lo dibuje
adb shell am broadcast -a android.appwidget.action.APPWIDGET_UPDATE -n $PKG/.widget.ReceptorWidget >/dev/null || true
sleep 2
sigue_viva "widget"

if adb logcat -d | grep -E "FATAL EXCEPTION|AndroidRuntime: (java|kotlin)" ; then
  echo "Hubo errores en el log"
  adb logcat -d -b crash
  exit 1
fi
echo "Prueba de humo superada"
