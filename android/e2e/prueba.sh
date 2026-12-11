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
    adb logcat -d | grep -E "jeffersonbatista|AndroidRuntime|FATAL|DEBUG  *:|libc  *:|lowmemorykiller|lmkd|ANR in" | tail -80
    echo "--- motivo del cierre según Android ---"
    adb shell dumpsys activity exit-info $PKG || true
    echo "--- arranque ---"
    cat "$OUT/arranque.txt" 2>/dev/null || true
    adb shell dumpsys activity activities | grep -E "ResumedActivity|jeffersonbatista" | head -20 || true
    captura "cierre" || true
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
  # Sin esto queda abierto el diálogo del permiso y, tras el force-stop, Android le entrega a él
  # el siguiente arranque: la app nunca se abre y parece que se cerró
  adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null || true
  adb shell am start -W -n $PKG/.MainActivity >/dev/null
  sleep 8
  sigue_viva "versión anterior"
  adb shell am force-stop $PKG
  echo "Actualizando encima"
fi
adb install -r "$APK"
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null || true
adb logcat -G 8M
adb logcat -c

adb shell am start -W -n $PKG/.MainActivity > "$OUT/arranque.txt" 2>&1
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

ver_texto() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null
  adb pull /sdcard/ui.xml "$OUT/ui.xml" >/dev/null
  grep -q "$1" "$OUT/ui.xml"
}
abrir() {
  adb shell am force-stop $PKG
  adb shell am start -W -n $PKG/.MainActivity >/dev/null
  sleep 6
  sigue_viva "reapertura"
}
# Según el día puede salir un recordatorio al entrar
tocar_texto "Entendido" && sleep 1 || true

# Modal de alertas: un gasto que pasa el tope de combustible (4,750) debe avisar al abrir, una sola vez
ir ajustes 10-ajustes-arriba
ir anotar 11-anotar-vacio
tocar_texto "Monto (RD" && sleep 1 && adb shell input text 5000
tocar_texto "Comercio" && sleep 1 && adb shell input text SHELL
sleep 1
# El teclado tapa "Guardar" en pantallas pequeñas: el primer "atrás" solo lo cierra
adb shell input keyevent KEYCODE_BACK
sleep 1
captura 12-anotar-lleno
tocar_texto "Guardar"
sleep 3
abrir
captura 13-modal-alertas
ver_texto "Pasaste el tope de Combustible" || { echo "No salió el modal del tope"; exit 1; }
tocar_texto "Entendido"
sleep 2
captura 14-panel-con-gasto
adb shell input swipe $((ANCHO / 2)) $((ALTO * 4 / 5)) $((ANCHO / 2)) $((ALTO / 5)) 300
sleep 1
captura 15-panel-abajo
abrir
if ver_texto "Pasaste el tope de Combustible"; then echo "El modal se repitió"; exit 1; fi

ir movimientos 03-movimientos
ir analisis 04-analisis
ir plan 05-plan
ir ajustes 06-ajustes
# Crear una categoría (hay que bajar hasta su tarjeta)
for _ in 1 2 3 4 5 6 7 8; do
  if ver_texto "Nueva categor"; then break; fi
  adb shell input swipe $((ANCHO / 2)) $((ALTO * 3 / 5)) $((ANCHO / 2)) $((ALTO * 2 / 5)) 400
  sleep 1
done
captura 06b-categorias
tocar_texto "Nueva categor"
sleep 1
tocar_texto "Nombre"
sleep 1
adb shell input text Mascotas
sleep 1
adb shell input keyevent KEYCODE_BACK
sleep 1
captura 06c-nueva-categoria
tocar_texto "Guardar"
sleep 2
for _ in 1 2 3; do
  if ver_texto "Mascotas"; then break; fi
  adb shell input swipe $((ANCHO / 2)) $((ALTO * 2 / 5)) $((ANCHO / 2)) $((ALTO * 3 / 5)) 400
  sleep 1
done
ver_texto "Mascotas" || { echo "No se creó la categoría"; exit 1; }
captura 06d-categoria-creada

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
