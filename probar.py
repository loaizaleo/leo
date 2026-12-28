#!/usr/bin/env python3
"""Prueba la app en un teléfono virtual: noticias, traducción y lectura sin internet."""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

APP = "io.github.loaizaleo.lector"
SALIDA = Path("salida")
TEMAS = re.findall(r'^    static final String [A-Z]+ = "([^"]+)"',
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


def foto(nombre):
    with open(SALIDA / f"{nombre}.png", "wb") as f:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=f, check=True)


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


# Recién encendido, el teléfono cambia de red y por momentos no encuentra ningún sitio.
seguidas = 0
for _ in range(60):
    conectado = ("&VALIDATED" in adb("shell", "dumpsys", "connectivity")
                 and "PING" in adb("shell", "ping", "-c", "1", "-W", "2", "arxiv.org"))
    seguidas = seguidas + 1 if conectado else 0
    if seguidas == 4:
        break
    time.sleep(3)
else:
    sys.exit("El teléfono virtual no tiene internet")

adb("install", str(SALIDA / "lector-de-leo.apk"))
adb("logcat", "-c")
adb("shell", "am", "start", "-W", "-n", f"{APP}/.MainActivity")
vacias = []
for numero, tema in enumerate(TEMAS, 1):
    tocar_pestana(tema)
    texto = "Descargando"
    for _ in range(20):
        time.sleep(1)
        texto = estado()
        if texto and not texto.startswith("Descargando"):
            break
    print(f"{tema}: {texto}", flush=True)
    foto(numero)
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
    foto("traducida-fallo")
    print(adb("shell", "free", "-m"))
    print("\n".join(l for l in adb("logcat", "-d").splitlines()
                    if re.search(r" (chromium|WebView\w*|cr_\w+|lowmemorykiller|lmkd|DEBUG|libc) *:|"
                                 r"(ActivityManager|Zygote).*(webview|lector|sandboxed)", l))[-12000:])
    sys.exit(f"{tema}: no se tradujo")


for tema in ["Rusia", "China y Asia"]:
    probar_traduccion(tema)
    foto(f"traducida {tema}")


def buscar(id=None, texto=None, contiene=None):
    """El primer elemento de la pantalla que cumpla lo pedido; espera a que aparezca."""
    for _ in range(20):
        for n in pantalla():
            if ((id is None or n.get("resource-id").endswith(f":id/{id}"))
                    and (texto is None or n.get("text") == texto)
                    and (contiene is None or contiene in n.get("text"))):
                return n
        time.sleep(1)
    foto("no-aparece")
    sys.exit(f"No aparece {id or ''} {texto or contiene or ''}: "
             f"{[n.get('text') for n in pantalla() if n.get('text')][:25]}")


def probar_fuentes():
    """Agrega una fuente en una pestaña nueva, guarda copia, la quita y la recupera."""
    tocar(buscar(id="fuentes"))
    tocar(buscar(id="agregar"))
    tocar(buscar(id="direccion"))
    # Una página, no su RSS: la app debe encontrarlo.
    adb("shell", "input", "text", "xkcd.com")
    adb("shell", "input", "keyevent", "KEYCODE_ENTER")
    buscar(contiene="RSS encontrado")
    print("Agregar:", buscar(id="rss").get("text").replace("\n", " "), "|",
          buscar(id="nombre").get("text"), "|", buscar(id="muestra").get("text")[:80])
    foto("fuentes-1")
    tocar(buscar(id="tema"))
    # Al final de la lista de pestañas.
    for _ in range(3):
        if any(n.get("text") == "Pestaña nueva…" for n in pantalla()):
            break
        adb("shell", "input", "swipe", "500", "1500", "500", "700", "300")
    tocar(buscar(texto="Pestaña nueva…"))
    tocar(buscar(id="tema_nuevo"))
    adb("shell", "input", "text", "Prueba")
    adb("shell", "input", "keyevent", "KEYCODE_ESCAPE")
    time.sleep(1)
    adb("shell", "input", "swipe", "500", "1600", "500", "600", "300")
    time.sleep(1)
    tocar(buscar(texto="Agregar"))
    buscar(texto="Prueba")
    for _ in range(20):
        if re.match(r"[1-9]\d* noticias", estado()):
            break
        time.sleep(1)
    else:
        sys.exit(f"La fuente agregada no trae noticias: {estado()}")
    print("Pestaña nueva:", estado(), flush=True)
    foto("fuentes-2")

    tocar(buscar(id="fuentes"))
    tocar(buscar(id="guardar_copia"))
    tocar(buscar(id="button1"))
    buscar(id="guardar_copia")
    foto("fuentes-3")
    tocar(buscar(id="quitar"))
    tocar(buscar(id="button1"))
    time.sleep(2)
    if any(n.get("text") == "Agregadas por ti" for n in pantalla()):
        sys.exit("No se quitó la fuente")
    tocar(buscar(id="recuperar_copia"))
    tocar(buscar(contiene="lector-de-leo-fuentes"))
    buscar(texto="Agregadas por ti")
    # Apagar la primera de las que trae la app (arXiv).
    tocar([n for n in pantalla() if n.get("resource-id") == f"{APP}:id/visible"][1])
    adb("shell", "am", "force-stop", APP)
    adb("shell", "am", "start", "-W", "-n", f"{APP}/.MainActivity")
    tocar(buscar(id="fuentes"))
    buscar(texto="Agregadas por ti")
    encendidas = [n.get("checked") for n in pantalla()
                  if n.get("resource-id") == f"{APP}:id/visible"]
    print("Después de cerrar la app:", encendidas[:3], flush=True)
    if encendidas[:3] != ["true", "false", "true"]:
        sys.exit("No se conservó la lista de fuentes")
    adb("shell", "input", "keyevent", "KEYCODE_BACK")
    buscar(id="estado")


probar_fuentes()


def probar_sin_internet(tema):
    """Cierra la app, corta internet y comprueba que se pueda leer lo guardado."""
    adb("shell", "input", "keyevent", "KEYCODE_HOME")
    time.sleep(3)
    adb("shell", "cmd", "connectivity", "airplane-mode", "enable")
    adb("shell", "am", "force-stop", APP)
    time.sleep(3)
    adb("shell", "am", "start", "-W", "-n", f"{APP}/.MainActivity")
    tocar_pestana(tema)
    texto = ""
    for _ in range(30):
        time.sleep(1)
        texto = estado()
        if texto.startswith("Sin internet"):
            break
    print(f"{tema} en modo avión: {texto}", flush=True)
    if not re.match(r"Sin internet: [1-9]", texto):
        sys.exit("No aparecen las noticias guardadas")
    if not any(n.get("resource-id") == f"{APP}:id/original" for n in pantalla()):
        sys.exit("No aparecen las traducciones guardadas")
    foto("sin-internet-1")
    tocar(next(n for n in pantalla() if n.get("resource-id") == f"{APP}:id/titulo"))
    for _ in range(30):
        time.sleep(2)
        nodos = {n.get("resource-id").split("/")[-1]: n.get("text") for n in pantalla()}
        if nodos.get("texto") and "cambiar_idioma" in nodos:
            break
    else:
        sys.exit("No se pudo leer ni traducir el artículo sin internet")
    time.sleep(10)
    foto("sin-internet-2")
    print("Artículo:", nodos["titulo"], "|", nodos["texto"][:300])


probar_sin_internet("Rusia")

errores = adb("logcat", "-d", "-s", "AndroidRuntime:E")
(SALIDA / "errores.txt").write_text(errores)
if "FATAL EXCEPTION" in errores:
    sys.exit(errores)
if vacias:
    sys.exit("Pestañas sin noticias: " + ", ".join(vacias))
