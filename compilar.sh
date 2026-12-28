#!/usr/bin/env bash
# Crea el APK solo con las herramientas oficiales de Android: no descarga nada
# ni agrega librerías de terceros.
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
    -I "$PLATAFORMA" --manifest app/AndroidManifest.xml --java "$SALIDA/gen" \
    --min-sdk-version 30 --target-sdk-version 36 \
    --version-code "$NUMERO" --version-name "0.1.$NUMERO" \
    -o "$SALIDA/base.apk"

find app/java "$SALIDA/gen" -name '*.java' > "$SALIDA/fuentes.txt"
javac --release 17 -encoding UTF-8 -Xlint:all,-options -Werror \
    -classpath "$PLATAFORMA" -d "$SALIDA/clases" @"$SALIDA/fuentes.txt"
find "$SALIDA/clases" -name '*.class' > "$SALIDA/clases.txt"
"$HERRAMIENTAS/d8" --release --min-api 30 --lib "$PLATAFORMA" \
    --output "$SALIDA/dex" @"$SALIDA/clases.txt"

zip -qj "$SALIDA/base.apk" "$SALIDA/dex/classes.dex"
"$HERRAMIENTAS/zipalign" -P 16 4 "$SALIDA/base.apk" "$SALIDA/alineado.apk"

# Versión de prueba: la firma se crea en cada compilación y no se guarda.
# Por eso hay que desinstalar la versión anterior antes de instalar una nueva.
CLAVE="$(openssl rand -hex 16)"
export CLAVE
keytool -genkeypair -keystore "$SALIDA/firma.p12" -storetype PKCS12 \
    -storepass:env CLAVE -alias prueba -keyalg RSA -keysize 3072 -validity 3650 \
    -dname "CN=Lector de Leo (prueba)"
"$HERRAMIENTAS/apksigner" sign --ks "$SALIDA/firma.p12" --ks-pass env:CLAVE \
    --out "$SALIDA/lector-de-leo.apk" "$SALIDA/alineado.apk"
rm "$SALIDA/firma.p12"
