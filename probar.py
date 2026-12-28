#!/usr/bin/env python3
"""Instala la app en un teléfono virtual, abre cada pestaña y comprueba que traiga noticias."""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

RAPIDO = "--rapido" in sys.argv  # Salta las pestañas y prueba solo la traducción.
APP = "io.github.loaizaleo.lector"
SALIDA = Path("salida")
TEMAS = re.findall(r'^    [A-Z]+\("([^"]+)"\)',
                   Path("app/java/io/github/loaizaleo/lector/Tema.java").read_text(), re.M)


def adb(*orden):
    return subprocess.run(["adb", *orden], capture_output=True, text=True, timeout=60).stdout


def pantalla():
    for _ in range(5):
        adb("shell", "uiautomator", "dump", "/sdcard/p.xml")
        try:
            texto = adb("shell", "cat", "/sdcard/p.xml")
            (SALIDA / "pantalla.xml").write_text(texto)
            return list(ET.fromstring(texto).iter("node"))
        except ET.ParseError:
            time.sleep(1)
    sys.exit("No se pudo leer la pantalla")


def bordes(nodo):
    return [int(n) for n in re.findall(r"\d+", nodo.get("bounds"))]


def tocar(nodo):
    x1, y1, x2, y2 = bordes(nodo)
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))


def tocar_pestana(tema):
    for _ in range(6):
        nodos = pantalla()
        pestana = next((n for n in nodos if n.get("text") == tema), None)
        x1, y1, x2, y2 = bordes(pestana) if pestana is not None else (0, 0, 0, 0)
        if x2 - x1 > 60:
            tocar(pestana)
            return
        barra = next(n for n in nodos if n.get("class") == "android.widget.HorizontalScrollView")
        x1, y1, x2, y2 = bordes(barra)
        alto = str((y1 + y2) // 2)
        adb("shell", "input", "swipe", str(x2 * 3 // 4), alto, str(x2 // 4), alto, "400")
        time.sleep(1)
    sys.exit(f"No aparece la pestaña {tema}")


def estado():
    return next((n.get("text") for n in pantalla()
                 if n.get("resource-id") == f"{APP}:id/estado"), "")


for _ in range(24):
    if "&VALIDATED" in adb("shell", "dumpsys", "connectivity"):
        break
    time.sleep(5)

adb("install", str(SALIDA / "lector-de-leo.apk"))
adb("logcat", "-c")
adb("shell", "am", "start", "-W", "-n", f"{APP}/.MainActivity")
vacias = []
for numero, tema in enumerate([] if RAPIDO else TEMAS, 1):
    tocar_pestana(tema)
    texto = "Descargando"
    for _ in range(20):
        time.sleep(1)
        texto = estado()
        if texto and not texto.startswith("Descargando"):
            break
    print(f"{tema}: {texto}", flush=True)
    with open(SALIDA / f"{numero}.png", "wb") as f:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=f, check=True)
    if not re.match(r"[1-9]\d* noticias", texto):
        vacias.append(tema)


def probar_traduccion(tema):
    """Descarga los idiomas de la pestaña y espera a que aparezcan titulares traducidos."""
    tocar_pestana(tema)
    time.sleep(2)
    boton = next((n for n in pantalla() if n.get("resource-id") == f"{APP}:id/traducir"), None)
    if boton is None:
        sys.exit(f"{tema}: no aparece el botón para traducir")
    print(f"{tema}: {boton.get('text')}", flush=True)
    tocar(boton)
    time.sleep(1)
    tocar(next(n for n in pantalla() if n.get("resource-id") == "android:id/button1"))
    inicio = time.time()
    while time.time() - inicio < 240:
        time.sleep(3)
        textos = [(n.get("resource-id").split("/")[-1], n.get("text")) for n in pantalla()]
        pares = [(textos[i - 1][1], t) for i, (r, t) in enumerate(textos) if r == "original"]
        if len(pares) >= 3:
            print(f"{tema}: traducido a los {time.time() - inicio:.0f} s")
            for traducido, original in pares:
                print(f"  {original}\n    -> {traducido}")
            return
    print("Pantalla:", [t for _, t in textos if t][:20])
    with open(SALIDA / "traducida-fallo.png", "wb") as f:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=f, check=True)
    print(adb("shell", "free", "-m"))
    print("\n".join(l for l in adb("logcat", "-d").splitlines()
                    if re.search(r" (chromium|WebView\w*|cr_\w+|lowmemorykiller|lmkd|DEBUG|libc) *:|"
                                 r"(ActivityManager|Zygote).*(webview|lector|sandboxed)", l))[-12000:])
    sys.exit(f"{tema}: no se tradujo")


traduccion = ["Rusia", "China y Asia"]
for tema in traduccion:
    probar_traduccion(tema)
    with open(SALIDA / f"traducida-{traduccion.index(tema)}.png", "wb") as f:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=f, check=True)

errores = adb("logcat", "-d", "-s", "AndroidRuntime:E")
(SALIDA / "errores.txt").write_text(errores)
if "FATAL EXCEPTION" in errores:
    sys.exit(errores)
if vacias:
    sys.exit("Pestañas sin noticias: " + ", ".join(vacias))
