#!/usr/bin/env bash
# Instala la app en un teléfono virtual, la abre y comprueba que lea las tres fuentes.
set -euo pipefail
cd "$(dirname "$0")"

# El teléfono virtual tarda un poco en tener internet después de encender.
for _ in $(seq 24); do
    if adb shell dumpsys connectivity | grep -q '&VALIDATED'; then echo "Con internet"; break; fi
    sleep 5
done

adb install salida/lector-de-leo.apk
adb logcat -c
adb shell am start -W -n io.github.loaizaleo.lector/.MainActivity
for _ in $(seq 12); do
    sleep 5
    adb shell uiautomator dump /sdcard/pantalla.xml > /dev/null 2>&1 || continue
    adb pull /sdcard/pantalla.xml salida/pantalla.xml > /dev/null
    if grep -q 'Toca una noticia' salida/pantalla.xml; then break; fi
done
adb exec-out screencap -p > salida/pantalla.png
adb logcat -d -s AndroidRuntime:E > salida/errores.txt
cat salida/errores.txt
! grep -q 'FATAL EXCEPTION' salida/errores.txt
ESTADO="$(grep -oE 'text="[^"]*Toca una noticia' salida/pantalla.xml)"
echo "$ESTADO"
[ "$(grep -oE '[1-9][0-9]* noticias' <<< "$ESTADO" | wc -l)" -eq 3 ]
