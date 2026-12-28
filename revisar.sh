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
! unzip -Z1 "$APK" | grep -E '\.(so|jar)$|^classes[0-9]+\.dex$'

# El único código de terceros es el motor de traducción, idéntico al paquete oficial.
[ "$(unzip -Z1 "$APK" | grep '^assets/' | sort)" = "$(cd app && find assets -type f | sort)" ]
PAQUETE=https://registry.npmjs.org/@browsermt/bergamot-translator/-/bergamot-translator-0.4.9.tgz
curl -sSfL "$PAQUETE" -o salida/motor.tgz
[ "$(openssl dgst -sha512 -binary salida/motor.tgz | base64 -w0)" = \
    "bNuuCwM/JnsIYQCKXcYKFT4Qc5vLMoB8Nbvz8ReIgs7xzebK8Sa+R8iEK8mLvNBe/WaZ6zrPaUQilLsRT/ea8Q==" ]
for ARCHIVO in bergamot-translator-worker.js bergamot-translator-worker.wasm; do
    cmp <(unzip -p "$APK" "assets/traductor/$ARCHIVO") \
        <(tar -xzOf salida/motor.tgz "package/worker/$ARCHIVO")
done
echo "Motor de traducción: idéntico al paquete oficial"

"$HERRAMIENTAS/dexdump" "$APK" > salida/dex.txt
CLASES="$(grep "Class descriptor" salida/dex.txt | grep -o "'L[^']*'" | tr -d "'" | sort)"
echo "Clases:"
echo "$CLASES"
[ -n "$CLASES" ]
! grep -v '^Lio/github/loaizaleo/lector/' <<< "$CLASES"

DIRECCIONES="$(unzip -p "$APK" classes.dex | strings | grep -oE 'https?://[^[:space:]]+' | sort -u)"
# La página interna del traductor usa una dirección ".invalid", que no existe en internet.
ESPERADAS="$( (echo https://traductor.invalid/index.html
    cd app/java/io/github/loaizaleo/lector
    grep -ohE 'https://[^"]+' Fuente.java Modelo.java) | sort -u)"
echo "Direcciones de internet:"
echo "$DIRECCIONES"
diff <(echo "$ESPERADAS") <(echo "$DIRECCIONES")

# Las fuentes que agrega cada persona no están en el APK. Pasan por el mismo descargador,
# que es el único que puede abrir conexiones.
CONEXIONES="$(grep -rlE 'openConnection|openStream|Socket\(|HttpClient' app/java | xargs -n1 basename)"
echo "Usa internet: $CONEXIONES (más las fuentes que agregue cada persona)"
[ "$CONEXIONES" = Descargador.java ]

sha256sum "$APK"
