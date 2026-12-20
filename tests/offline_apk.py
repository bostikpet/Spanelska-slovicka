"""Run only on a fresh, disposable Android CI emulator (English AOSP)."""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PACKAGE = "cz.spanelskaslovicka.app"


def adb(*args):
    return subprocess.check_output(["adb", *args], timeout=60, text=True).strip()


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
    install(apk)
    start()
    tap("android.widget.EditText")
    shell("input", "text", "Offline")
    tap("Uložit")
    tap("Zahájit test · 20 slovíček")
    find("Otázka 1 / 20")
    tap("Nevím")
    tap("Domů")
    tap("Nastavení a výsledky")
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
    tap("Obnovit")
    filename = "spanelstina-zaloha.json"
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
    find("Pokračovat v testu")
    shell("am", "force-stop", PACKAGE)
    install(apk)
    start()
    find("¡Hola, Offline!")
    tap("Pokračovat v testu")
    find("Otázka 2 / 20")
    print("Offline quiz, backup restore and in-place reinstall passed.")


if __name__ == "__main__":
    try:
        main(sys.argv[1])
    except Exception as exc:
        print(f"::error::{str(exc)[:700]}")
        raise
