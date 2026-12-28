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

# "x y" del centro del primer elemento que contiene el texto
coords_de() {
  adb shell rm -f /sdcard/ui.xml
  salida=$(adb shell uiautomator dump /sdcard/ui.xml 2>&1)
  case "$salida" in *ERROR*) echo "uiautomator: $salida" >&2 ;; esac
  adb pull /sdcard/ui.xml "$OUT/ui.xml" >/dev/null
  python3 - "$OUT/ui.xml" "$1" <<'PY'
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
}

tocar_texto() {
  coords=$(coords_de "$1")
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
for _ in 1 2 3; do adb shell input swipe $((ANCHO / 2)) $((ALTO * 3 / 5)) $((ANCHO / 2)) $((ALTO / 5)) 300; sleep 1; done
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
# Baja hasta que el texto quede en el centro de la pantalla, lejos de las barras que lo taparían
bajar_hasta() {
  antes=
  for _ in $(seq 1 30); do
    y=$(coords_de "$1" | cut -d' ' -f2)
    if [ -n "$y" ] && [ "$y" -lt $((ALTO * 3 / 4)) ]; then return 0; fi
    # Ya está al final de la página: no sube más, pero se ve
    if [ -n "$y" ] && [ "$y" = "$antes" ]; then return 0; fi
    antes=$y
    adb shell input swipe $((ANCHO / 2)) $((ALTO * 3 / 5)) $((ANCHO / 2)) $((ALTO * 2 / 5)) 400
    sleep 1
  done
  echo "No llegué a '$1'. En pantalla:"
  grep -o 'text="[^"]*"' "$OUT/ui.xml" | sort -u | head -60
  captura "fallo-bajar" || true
  return 1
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
ir ajustes/permisos 10b-permisos
ir ajustes/conexion 10c-conexion
ir ajustes/privacidad 10d-privacidad
ir ajustes/pagos 10e-pagos
ir anotar 11-anotar-vacio
tocar_texto "Monto (RD" && sleep 1 && adb shell input text 5000
tocar_texto "Comercio" && sleep 1 && adb shell input text SHELL
sleep 1
# Sin cerrar el teclado: "Guardar" tiene que quedar a la vista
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
# Crear una categoría
ir ajustes/categorias 06a-categorias-arriba
bajar_hasta "Nueva categor"
captura 06b-categorias
tocar_texto "Nueva categor"
sleep 1
tocar_texto "Nombre"
sleep 1
adb shell input text Mascotas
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

# Con cobros puestos: límite diario y pregunta del ahorro (cifras inventadas)
poner_cobro() {
  bajar_hasta "$1"
  tocar_texto "$1"
  sleep 1
  tocar_texto "android.widget.EditText"
  sleep 1
  adb shell input text 200000
  sleep 1
  tocar_texto "Listo"
  sleep 2
}
# Cierra lo que pregunte al entrar, menos el ahorro, que se comprueba aparte
cerrar_avisos() {
  for _ in 1 2 3 4 5; do
    if ver_texto "Todavía no"; then tocar_texto "Todavía no"
    elif ver_texto "Entendido"; then tocar_texto "Entendido"
    elif ver_texto "Algo se mueve" || ver_texto "Continuar"; then
      # Celebración a pantalla completa: primero el huevo, luego el dragón
      captura 37a-celebracion-antes
      sleep 4
      captura 37b-celebracion
      sigue_viva "celebración"
      tocar_texto "Continuar"
    elif ver_texto "se va a llamar"; then
      # Al cumplir el ahorro, el huevo de la mascota eclosiona y pide nombre
      captura 37-eclosion
      tocar_texto "Nombre" && sleep 1 && adb shell input text Ceniza && sleep 1
      tocar_texto "Listo"
    else break; fi
    sleep 2
  done
}
abrir
ir ajustes/dinero 20-ajustes-dinero
poner_cobro "Cobro del 15"
poner_cobro "Cobro del 30"
# La calculadora de arriba ya muestra el efecto; nada se guarda hasta tocar "Guardar cambios"
captura 39-calculadora-probando
ir ajustes 39b-ajustes-sin-guardar
ver_texto "sin guardar" || { echo "Se perdió lo que se estaba probando"; exit 1; }
ir ajustes/dinero 39c-dinero-de-vuelta
tocar_texto "Guardar cambios" || { echo "No salió Guardar cambios"; exit 1; }
sleep 2
captura 40-calculadora-guardada
# Las preguntas solo salen sobre el Panel
ir panel 21-pregunta-ahorro
ver_texto "Primero tu ahorro" || { echo "No preguntó por el ahorro"; exit 1; }
tocar_texto "Más tarde"
sleep 2
cerrar_avisos
captura 22-panel-con-cobros
ver_texto "Hoy puedes gastar" || { echo "No salió el límite diario"; exit 1; }
abrir
ver_texto "última vez" || { echo "No insistió con el ahorro"; exit 1; }
tocar_texto "Ya lo moví"
sleep 2
cerrar_avisos
abrir
if ver_texto "Primero tu ahorro"; then echo "Volvió a pedir un ahorro ya hecho"; exit 1; fi
cerrar_avisos
bajar_hasta "De dónde sale"
tocar_texto "De dónde sale"
sleep 1
captura 23-de-donde-sale

ir anotar 07-anotar
tocar_texto "Monto (RD" && sleep 1 && adb shell input text 100
sleep 1
captura 07b-efecto-al-anotar
ver_texto "Hoy te quedarán" || { echo "No dijo cómo queda el día"; exit 1; }
adb shell input keyevent KEYCODE_BACK
sleep 1
# Con algo escrito no se cierra sin preguntar
adb shell input keyevent KEYCODE_BACK
sleep 1
captura 07c-descartar
tocar_texto 'text="Descartar"' || { echo "Se cerró sin preguntar"; exit 1; }
sleep 1

# Las mismas pantallas en un teléfono de tamaño normal
adb shell wm size 1080x2340
adb shell wm density 420
sleep 2
abrir
cerrar_avisos
captura 30-panel-normal
# La mascota: su pantalla al tocarla
if tocar_texto "Nivel "; then
  sleep 2
  sigue_viva "mascota"
  captura 36-mascota-detalle
  ver_texto "Para subir al nivel" || bajar_hasta "Para subir al nivel" || { echo "No dice cómo subir de nivel"; exit 1; }
  adb shell input swipe $((ANCHO / 2)) 1700 $((ANCHO / 2)) 500 400
  sleep 1
  captura 36b-mascota-camino
  if adb logcat -d -s Dragon | grep "Sin 3D"; then echo "::warning::El emulador no pudo dibujar en 3D"; fi
  adb shell input keyevent KEYCODE_BACK
  sleep 1
fi
# La campanita: alertas vigentes e historial de notificaciones
if tocar_texto 'content-desc="Notificaciones'; then
  sleep 2
  sigue_viva "notificaciones"
  captura 38-notificaciones
  adb shell input keyevent KEYCODE_BACK
  sleep 1
fi
ir movimientos 31-movimientos-normal
# El detalle de un movimiento
tocar_texto "Shell" || { echo "No está el gasto anotado"; exit 1; }
sleep 1
captura 31b-detalle-movimiento
adb shell input keyevent KEYCODE_BACK
sleep 1
ir analisis 32-analisis-normal
ir plan 33-plan-normal
# El botón del centro abre el registro desde cualquier pestaña
tocar_texto 'content-desc="Anotar"' || { echo "No está el botón de anotar"; exit 1; }
sleep 2
captura 33b-anotar-normal
ver_texto "Shell" || { echo "No sugirió el comercio usado"; exit 1; }
adb shell input keyevent KEYCODE_BACK
sleep 1
if ver_texto "Categoría (si no"; then adb shell input keyevent KEYCODE_BACK; sleep 1; fi
ir ajustes 34-ajustes-normal
ir ajustes/dinero 34b-dinero-normal
ir chat 35-chat-normal

# Con más datos y en los estados menos vistos
anotar_gasto() {
  ir anotar "$3"
  tocar_texto "Monto (RD" && sleep 1 && adb shell input text "$1"
  tocar_texto "Comercio" && sleep 1 && adb shell input text "$2"
  sleep 1
  tocar_texto "Guardar"
  sleep 2
  sigue_viva "anotar $2"
}
anotar_gasto 850 KFC 50-anotar
anotar_gasto 1240.50 BRAVO 50-anotar
anotar_gasto 390 UBER 50-anotar
anotar_gasto 700 TIENDA%sNUEVA 50-anotar
ir movimientos 51-movimientos-lleno
# Bajar con el dedo sincroniza (aquí no hay servidor: debe avisar y seguir)
adb shell input swipe 540 700 540 1700 300
sleep 1
sleep 1
captura 52-bajar-sincroniza
sigue_viva "bajar para sincronizar"
sleep 5
tocar_texto "Bravo" && sleep 1
if tocar_texto "Dividir en varias"; then sleep 1; captura 53-dividir; adb shell input keyevent KEYCODE_BACK; sleep 1; fi
adb shell input keyevent KEYCODE_BACK
sleep 1
ir movimientos 54-movimientos
tocar_texto 'content-desc="Quincena anterior"' && sleep 1 && captura 55-quincena-vacia
ir analisis 56-analisis-lleno
adb shell input swipe 540 1700 540 500 400
sleep 1
captura 57-analisis-abajo
ir plan 58-plan
tocar_texto "Nueva meta" && sleep 1 && captura 59-nueva-meta
adb shell input keyevent KEYCODE_BACK
sleep 1
ir chat 60-chat
tocar_texto "Cómo voy con mis metas" && sleep 4 && captura 61-chat-sin-servidor
sigue_viva "chat sin servidor"
# Con la letra grande del teléfono
adb shell settings put system font_scale 1.3
sleep 3
abrir
cerrar_avisos
captura 70-letra-panel
adb shell input swipe 540 1700 540 500 400
sleep 1
captura 71-letra-panel-abajo
ir movimientos 72-letra-movimientos
ir plan 73-letra-plan
ir ajustes 74-letra-ajustes
ir ajustes/dinero 75-letra-dinero
ir chat 76-letra-chat
ir anotar 77-letra-anotar
adb shell settings put system font_scale 1.0
sleep 2
adb shell wm size reset
adb shell wm density reset
sleep 2
abrir
cerrar_avisos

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
