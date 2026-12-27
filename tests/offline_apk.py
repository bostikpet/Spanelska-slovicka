"""Run only on a fresh, disposable Android CI emulator (English AOSP)."""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PACKAGE = "cz.spanelskaslovicka.app"


def adb(*args):
    return subprocess.check_output(["adb", *args], timeout=180 if "instrument" in args else 60, text=True).strip()


def shell(*args):
    return adb("shell", *args)


def find(label, *, item=False):
    deadline = time.monotonic() + 40
    labels = []
    while time.monotonic() < deadline:
        time.sleep(0.6)
        status = shell("uiautomator", "dump", "/data/local/tmp/test-screen.xml")
        if "dumped" not in status:
            continue
        dump = adb("exec-out", "cat", "/data/local/tmp/test-screen.xml")
        if "</hierarchy>" not in dump:
            continue
        tree = ET.fromstring(dump[dump.index("<hierarchy"):dump.index("</hierarchy>") + 12])
        labels = []
        for node in tree.iter("node"):
            text = node.get("text", "")
            if text:
                labels.append(text)
            if (text.casefold() == label.casefold() or node.get("class") == label or
                    node.get("resource-id") == label):
                if item:
                    parents = {child: parent for parent in tree.iter() for child in parent}
                    while node in parents and node.get("focusable") != "true" and node.get("clickable") != "true":
                        node = parents[node]
                return node
    raise RuntimeError(f"Missing {label!r}, visible labels {labels}")


def tap(label):
    x, y, right, bottom = map(int, re.findall(r"\d+", find(label).get("bounds")))
    shell("input", "tap", str((x + right) // 2), str((y + bottom) // 2))


def start():
    shell("am", "start", "-W", "-n", PACKAGE + "/.MainActivity")


def install(apk):
    if "Success" not in adb("install", "-r", apk):
        raise RuntimeError("APK installation failed")


def snapshot(name, landmark="Klábosník"):
    find(landmark)
    dump = adb("exec-out", "cat", "/data/local/tmp/test-screen.xml")
    nodes = ET.fromstring(dump[dump.index("<hierarchy"):dump.index("</hierarchy>")+12])
    version = next(n for n in nodes.iter("node") if re.fullmatch(r"1[.]0 [(][1-9][0-9]*[)]",n.get("text","")))
    bounds = lambda n: list(map(int,re.findall(r"-?\d+",n.get("bounds",""))))
    frame = bounds(next(nodes.iter("node")))
    x,y,right,bottom = bounds(version)
    if not (x < right == frame[2] and y < bottom <= frame[3]):
        raise RuntimeError("APK footer outside screen")
    for node in nodes.iter("node"):
        if node.get("clickable")=="true" and bounds(node)[1]<bottom and bounds(node)[3]>y and node.get("package")==PACKAGE:
            raise RuntimeError("Control overlaps APK footer")
    os.makedirs("screenshots", exist_ok=True)
    png = subprocess.check_output(["adb", "exec-out", "screencap", "-p"], timeout=20)
    if not png.startswith(b"\x89PNG"):
        raise RuntimeError("Missing emulator screenshot")
    with open(f"screenshots/{name}.png", "wb") as file:
        file.write(png)


def main(apk):
    if not adb("get-serialno").startswith("emulator-"):
        raise RuntimeError("Disposable emulator required")
    shell("cmd", "connectivity", "airplane-mode", "enable")
    shell("svc", "wifi", "disable")
    if shell("settings", "get", "global", "airplane_mode_on") != "1":
        raise RuntimeError("Airplane mode unavailable")
    shell("wm", "density", "240")
    shell("input", "keyevent", "KEYCODE_WAKEUP")
    shell("wm", "dismiss-keyguard")
    shell("cmd", "uimode", "night", "no")
    previous = "previous.apk"
    upgrade = os.path.isfile(previous)
    install(previous if upgrade else apk)
    if not upgrade:
        install("espeak.apk")
        shell("settings", "put", "secure", "tts_default_synth", "com.reecedunn.espeak")
        shell("am","start","-W","-n","com.reecedunn.espeak/.eSpeakActivity")
        time.sleep(6)
        shell("input","keyevent","KEYCODE_HOME")
        install("suite/app-debug-androidTest.apk")
        output = shell("am", "instrument", "-w", PACKAGE + ".test/" + PACKAGE + ".RegressionRunner")
        if "PASS_070" not in output:
            raise RuntimeError("Instrumentation failed: " + output.replace("\n", " ")[:600])
    start()
    tap("android.widget.EditText")
    shell("input", "text", "Offline")
    tap("Uložit")
    if not upgrade:
        snapshot("new")
    tap("Zahájit test · 20 slovíček")
    find("Otázka 1 / 20")
    tap("Nevím")
    tap("Domů")
    shell("am", "force-stop", PACKAGE)
    if upgrade:
        install(apk)
    start()
    find("¡Hola, Offline!")
    find("Test · 1 z 20 hotovo")
    snapshot("light")
    tap("Nový test")
    tap("Zrušit")
    find("Test · 1 z 20 hotovo")
    tap("Nastavení a výsledky")
    tap("Výslovnost")
    if find("Vypnuto").get("checked") != "true":
        raise RuntimeError("Autoplay must be opt-in")
    if upgrade:
        # The clean AOSP release emulator normally has no Spanish voice.
        find("Žádný dostupný offline hlas.")
        tap("Vyzkoušet hlas")
        find("Offline výslovnost")
        tap("Zavřít")
    tap("Pomalejší")
    tap("Zpět do nastavení")
    tap("Výslovnost")
    if find("Pomalejší").get("checked") != "true":
        raise RuntimeError("Speech rate not persisted")
    snapshot("speech", "Vyzkoušet hlas")
    tap("Zpět do nastavení")
    tap("Tmavý")
    if find("Tmavý").get("checked") != "true":
        raise RuntimeError("Dark override not selected")
    snapshot("settings-dark","Změnit jméno")
    tap("Světlý")
    snapshot("settings-light","Změnit jméno")
    tap("Podle systému")
    tap("Exportovat zálohu")
    tap("SAVE")
    find("Pokračovat v testu")
    # Change persisted progress so the restore must actually roll it back.
    tap("Pokračovat v testu")
    find("Otázka 2 / 20")
    tap("Nevím")
    tap("Domů")
    tap("Nastavení a výsledky")
    tap("Obnovit zálohu")
    filename = "klabosnik-zaloha.json"
    # Activate the document tile rather than its non-clickable caption.
    document = find(filename, item=True)
    print(f"::notice::Document tile {document.attrib}", flush=True)
    if document.get("enabled") != "true":
        raise RuntimeError("Backup file is disabled in DocumentsUI")
    x, y, right, bottom = map(int, re.findall(r"\d+", document.get("bounds")))
    shell("input", "tap", str((x + right) // 2), str((y + bottom) // 2))
    time.sleep(2)
    if "documentsui" in shell("dumpsys", "window", "|", "grep", "mCurrentFocus").lower():
        # Navigate by keyboard when the picker consumes touch as selection.
        for _ in range(18):
            shell("input", "keyevent", "KEYCODE_TAB")
            if find(filename, item=True).get("focused") == "true":
                shell("input", "keyevent", "KEYCODE_ENTER")
                break
        else:
            raise RuntimeError("Cannot focus backup document")
    tap("Obnovit")
    find("Test · 1 z 20 hotovo")
    shell("am", "force-stop", PACKAGE)
    shell("cmd", "uimode", "night", "yes")
    start()
    find("¡Hola, Offline!")
    tap("Pokračovat v testu")
    find("Otázka 2 / 20")
    tap("Domů")
    tap("Ruční psaní")
    if find("Španělština → čeština").get("checked") != "true":
        raise RuntimeError("Changing mode changed the direction")
    tap("Oba směry")
    tap("Nový test")
    tap("Zahájit nový")
    find("Otázka 1 / 20")
    find("android.widget.EditText")
    tap("Domů")
    find("Test · 0 z 20 hotovo")
    if find("Oba směry").get("checked") != "true":
        raise RuntimeError("Mode did not persist")
    tap("Zdroj · Obecný slovník  ▾")
    tap("Fiesta 1")
    if find("Oba směry").get("checked") != "true":
        raise RuntimeError("Source changed the direction")
    tap("Vybrané skupiny: 15 z 16  ▾")
    tap("Vše")
    tap("Žádné")
    tap("Lekce 1")
    tap("Použít")
    shell("am", "force-stop", PACKAGE)
    start()
    find("Lekce 1  ▾")
    tap("Nový test")
    tap("Zahájit nový")
    find("Otázka 1 / 20")
    find("android.widget.EditText")
    tap("Nevím")
    tap("Domů")
    tap("Zdroj · Fiesta 1  ▾")
    tap("Obecný slovník")
    tap("Pokračovat v testu")
    find("Otázka 2 / 20")
    tap("Domů")
    snapshot("dark")
    shell("wm", "density", "420")
    shell("am", "force-stop", PACKAGE)
    start()
    shell("settings", "put", "secure", "show_ime_with_hard_keyboard", "1")
    for theme in ("dark","light"):
        if theme == "light":
            shell("cmd", "uimode", "night", "no")
            shell("am", "force-stop", PACKAGE)
            start()
        snapshot("home-" + theme)
        tap("Pokračovat v testu")
        snapshot("question-" + theme, "Fiesta 1 · Lekce 1")
        tree = adb("exec-out","cat","/data/local/tmp/test-screen.xml")
        if ("Přehrát španělsky" in tree) != ("Španělština → čeština" in tree):
            raise RuntimeError("Unexpected speaker before grading")
        tap("android.widget.EditText")
        shell("input", "text", "zzztest")
        find("Ověřit")
        if "mInputShown=true" not in shell("dumpsys", "input_method"):
            raise RuntimeError("Soft keyboard not visible")
        snapshot("ime-" + theme,"zzztest")
        tap("Ověřit")
        find("Tvoje odpověď: zzztest")
        snapshot("result-" + theme,"Další otázka")
        if "Přehrát španělsky" not in adb("exec-out","cat","/data/local/tmp/test-screen.xml"):
            raise RuntimeError("No speaker after grading")
        tap("Domů")
        find("Klábosník")
    shell("settings", "put", "system", "font_scale", "1.3")
    shell("wm", "density", "520")
    shell("am", "force-stop", PACKAGE)
    start()
    snapshot("compact")
    for _ in range(2):
        shell("input", "swipe", "540", "1600", "540", "300", "500")
        time.sleep(0.6)
    find("Nastavení a výsledky")
    with open("screenshots/compact-bottom.png", "wb") as file:
        file.write(subprocess.check_output(["adb", "exec-out", "screencap", "-p"], timeout=20))
    print("Offline quiz, backup, process restart, night mode and replacement passed. Upgrade:", upgrade)


if __name__ == "__main__":
    try:
        main(sys.argv[1])
    except Exception as exc:
        print(f"::error::{str(exc)[:700]}")
        raise
