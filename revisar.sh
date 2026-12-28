#!/usr/bin/env bash
# Revisa el APK terminado. Falla si pide otro permiso, si trae código que no
# está en este repositorio o si menciona una dirección de internet no prevista.
set -euo pipefail
cd "$(dirname "$0")"

APK=salida/lector-de-leo.apk
HERRAMIENTAS="$ANDROID_HOME/build-tools/36.0.0"

"$HERRAMIENTAS/apksigner" verify "$APK"

PERMISOS="$("$HERRAMIENTAS/aapt2" dump permissions "$APK" | grep -o "name='[^']*'" | sort -u)"
echo "Permisos: $PERMISOS"
[ "$PERMISOS" = "name='android.permission.INTERNET'" ]

echo "Archivos:"
unzip -Z1 "$APK" | sort
! unzip -Z1 "$APK" | grep -E '\.(so|jar)$|^assets/|^classes[0-9]+\.dex$'

"$HERRAMIENTAS/dexdump" "$APK" > salida/dex.txt
CLASES="$(grep "Class descriptor" salida/dex.txt | grep -o "'L[^']*'" | tr -d "'" | sort)"
echo "Clases:"
echo "$CLASES"
[ -n "$CLASES" ]
! grep -v '^Lio/github/loaizaleo/lector/' <<< "$CLASES"

DIRECCIONES="$(unzip -p "$APK" classes.dex | strings | grep -oE 'https?://[^[:space:]]+' | sort -u)"
ESPERADAS="$(grep -ohE 'https://[^"]+' app/java/io/github/loaizaleo/lector/Fuente.java | sort -u)"
echo "Direcciones de internet:"
echo "$DIRECCIONES"
[ "$DIRECCIONES" = "$ESPERADAS" ]

sha256sum "$APK"
