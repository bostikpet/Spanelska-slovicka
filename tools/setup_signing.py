"""One-time owner setup on Android/Termux. Never run on a CI runner."""
import base64
import getpass
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import warnings

REPO = "bostikpet/Spanelska-slovicka"
ENV = "android-release"
ROOT = f"repos/{REPO}/environments/{ENV}"
KEY = Path.home() / ".spanelska" / "release.p12"
DOWNLOADS = Path.home() / "storage" / "downloads"


def require(condition, message):
    if not condition:
        raise SystemExit(message)


def gh(*args, data=b""):
    result = subprocess.run(["gh", *args], input=data, capture_output=True)
    require(result.returncode == 0, "GitHub odmítl operaci " + args[0] +
            ". Zkontrolujte přihlášení, práva vlastníka a nastavení prostředí.")
    return result.stdout


def api(endpoint):
    return json.loads(gh("api", endpoint))


def check_environment():
    require(api("user")["login"].lower() == "bostikpet", "Použijte účet vlastníka.")
    require(api(f"repos/{REPO}/branches/main")["protected"], "main není chráněná.")
    config = api(ROOT)
    policy = config.get("deployment_branch_policy") or {}
    require(policy.get("custom_branch_policies"), "Nastavte Selected branches and tags.")
    rules = api(ROOT + "/deployment-branch-policies")
    require(rules["total_count"] == 1 and
            [(r["type"], r["name"]) for r in rules["branch_policies"]] == [("branch", "main")],
            "Povolte pouze Branch main.")
    require(not any(r["type"] != "branch_policy" for r in config["protection_rules"]),
            "Zkontrolujte pravidla prostředí. Skript je nemění.")


def certificate(key, password, create=False):
    args = ["keytool", "-keystore", str(key), "-alias", "spanelska",
            "-storetype", "PKCS12", "-storepass:env", "LOCAL_STORE_PASS"]
    if create:
        args += ["-genkeypair", "-keyalg", "RSA", "-keysize", "3072",
                 "-validity", "15000", "-dname", "CN=Spanelska slovicka"]
    else:
        args += ["-exportcert"]
    result = subprocess.run(args, env=dict(os.environ, LOCAL_STORE_PASS=password),
                            stdin=subprocess.DEVNULL, capture_output=True)
    require(result.returncode == 0, "Chyba keytool. Ověřte heslo a soubor, nevytvářejte náhradní klíč.")
    return hashlib.sha256(result.stdout).hexdigest()


def main():
    os.umask(0o077)
    warnings.simplefilter("error", getpass.GetPassWarning)
    require(sys.stdin.isatty() and not os.getenv("CI"), "Použijte soukromý terminál.")
    for name in ("GH_DEBUG", "DEBUG", "GH_TOKEN", "GITHUB_TOKEN"):
        os.environ.pop(name, None)
    os.environ["GH_HOST"] = "github.com"
    require(DOWNLOADS.is_dir(), "Spusťte termux-setup-storage.")
    check_environment()
    existing = {s["name"] for s in api(ROOT + "/secrets")["secrets"]}
    pins = {v["name"]: v["value"] for v in api(ROOT + "/variables")["variables"]}
    pin = pins.get("SPAN_CERT_SHA256")
    create = not KEY.exists()
    require(not create or (not pin and not existing), "Nejdřív obnovte původní klíč ze zálohy.")
    require(pin or not existing.intersection({"SPAN_KEYSTORE_BASE64", "SPAN_STORE_PASSWORD"}),
            "Existují tajné hodnoty bez otisku. Zastavuji bez přepsání.")
    password = getpass.getpass("Heslo PKCS12 ze správce hesel (alespoň 24 znaků A-Z a-z 0-9): ")
    require(len(password) >= 24 and password.isascii() and password.isalnum(), "Nevhodný formát hesla.")
    if create:
        require(password == getpass.getpass("Zopakujte heslo: "), "Hesla se liší.")
        KEY.parent.mkdir(mode=0o700, exist_ok=True)
        certificate(KEY, password, create=True)
    digest = certificate(KEY, password)
    require(not pin or digest == pin, "Jiný certifikát. Zastavuji bez přepsání.")
    print("Veřejný otisk SHA-256:", digest)
    backup = DOWNLOADS / "Spanelska-backup.p12"
    restored = DOWNLOADS / "Spanelska-restore.p12"
    data = KEY.read_bytes()
    if not backup.exists():
        with backup.open("xb") as file:
            file.write(data)
    require(backup.read_bytes() == data, "V Downloads je jiná záloha.")
    input("Uložte zálohu mimo telefon a GitHub. Obnovte ji jako Spanelska-restore.p12 do Downloads a stiskněte Enter. ")
    require(restored.is_file() and restored.read_bytes() == data and
            certificate(restored, password) == digest, "Obnova selhala. Žádné tajné hodnoty nebyly odeslány.")
    check_environment()
    options = ["--repo", REPO, "--env", ENV]
    if not pin:
        gh("variable", "set", "SPAN_CERT_SHA256", *options, "--body", digest)
    gh("secret", "set", "SPAN_KEYSTORE_BASE64", *options, data=base64.b64encode(data))
    gh("secret", "set", "SPAN_STORE_PASSWORD", *options, data=password.encode())
    print("Hotovo. Odstraňte obě kopie z Downloads. Zálohu mimo telefon uschovejte.")


if __name__ == "__main__":
    main()
