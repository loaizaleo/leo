#!/usr/bin/env bash
# Crea el APK solo con las herramientas oficiales de Android y no descarga nada. Lo único
# de terceros es el motor de traducción: ver app/assets/traductor/LICENCIA.txt.
#   Uso: ./compilar.sh <número de versión>
set -euo pipefail
cd "$(dirname "$0")"

NUMERO="${1:-1}"
HERRAMIENTAS="$ANDROID_HOME/build-tools/36.0.0"
PLATAFORMA="$ANDROID_HOME/platforms/android-36/android.jar"
SALIDA=salida

rm -rf "$SALIDA"
mkdir -p "$SALIDA/gen" "$SALIDA/clases" "$SALIDA/dex"

"$HERRAMIENTAS/aapt2" compile --dir app/res -o "$SALIDA/res.zip"
"$HERRAMIENTAS/aapt2" link "$SALIDA/res.zip" \
    -I "$PLATAFORMA" -A app/assets --manifest app/AndroidManifest.xml --java "$SALIDA/gen" \
    --min-sdk-version 30 --target-sdk-version 36 \
    --version-code "$NUMERO" --version-name "0.5.$NUMERO" \
    -o "$SALIDA/base.apk"

find app/java "$SALIDA/gen" -name '*.java' > "$SALIDA/fuentes.txt"
javac --release 17 -encoding UTF-8 -Xlint:all,-options -Werror \
    -classpath "$PLATAFORMA" -d "$SALIDA/clases" @"$SALIDA/fuentes.txt"
find "$SALIDA/clases" -name '*.class' > "$SALIDA/clases.txt"
"$HERRAMIENTAS/d8" --release --min-api 30 --lib "$PLATAFORMA" \
    --output "$SALIDA/dex" @"$SALIDA/clases.txt"

zip -qj "$SALIDA/base.apk" "$SALIDA/dex/classes.dex"
"$HERRAMIENTAS/zipalign" -P 16 4 "$SALIDA/base.apk" "$SALIDA/alineado.apk"

# FIRMA es la clave de la app en base64, guardada como secreto en GitHub. Con ella
# Android acepta actualizar sin desinstalar. Si falta, se firma con una clave temporal.
# La contraseña del archivo es pública a propósito: lo que se protege es la clave.
if [ -n "${FIRMA:-}" ]; then
    echo "Firma: fija"
    base64 -d <<< "$FIRMA" > "$SALIDA/firma.p12"
else
    echo "Firma: temporal"
    keytool -genkeypair -keystore "$SALIDA/firma.p12" -storetype PKCS12 \
        -storepass lector-de-leo -alias lector -keyalg EC -groupname secp256r1 \
        -validity 3650 -dname "CN=Lector de Leo (temporal)"
fi
"$HERRAMIENTAS/apksigner" sign --ks "$SALIDA/firma.p12" --ks-pass pass:lector-de-leo \
    --out "$SALIDA/lector-de-leo.apk" "$SALIDA/alineado.apk"
rm "$SALIDA/firma.p12"
