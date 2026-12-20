"""One-time owner setup on Android/Termux. Never run on a CI runner."""
import base64
import getpass
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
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


def openssl(*args, data=b"", password=None):
    env = os.environ.copy()
    if password is not None:
        env["LOCAL_STORE_PASS"] = password
    result = subprocess.run(["openssl", *args], input=data, capture_output=True, env=env)
    require(result.returncode == 0,
            "OpenSSL odmítl operaci. Ověřte heslo a soubor. Původní klíč nemažte.")
    return result.stdout


def certificate(data, password):
    # Decrypted material stays in memory. Never print OpenSSL output on failure.
    pem = openssl("pkcs12", "-nodes", "-passin", "env:LOCAL_STORE_PASS",
                  data=data, password=password)
    require(pem.count(b"-----BEGIN PRIVATE KEY-----") == 1 and
            pem.count(b"-----BEGIN CERTIFICATE-----") == 1 and
            b"friendlyName: spanelska" in [line.strip() for line in pem.splitlines()],
            "Očekávám jediný klíč a certifikát s aliasem spanelska.")
    pub = openssl("pkey", "-pubout", data=pem)
    openssl("x509", "-noout", "-checkend", "0", data=pem)
    require(pub == openssl("x509", "-pubkey", "-noout", data=pem),
            "Klíč neodpovídá certifikátu.")
    return hashlib.sha256(openssl("x509", "-outform", "DER", data=pem)).hexdigest()


def create_store(key, password):
    require(not os.path.lexists(key), "Existující klíč nebude přepsán.")
    with tempfile.TemporaryDirectory(dir=key.parent) as work:
        encrypted = str(Path(work) / "encrypted.pem")
        cert = openssl("req", "-newkey", "rsa:3072", "-x509", "-keyout", encrypted,
                       "-passout", "env:LOCAL_STORE_PASS", "-sha256", "-days", "15000",
                       "-subj", "/CN=Spanelska slovicka", password=password)
        store = openssl("pkcs12", "-export", "-inkey", encrypted, "-name", "spanelska",
                        "-iter", "100000", "-passin", "env:LOCAL_STORE_PASS",
                        "-passout", "env:LOCAL_STORE_PASS", data=cert, password=password)
    certificate(store, password)
    # Publish only a complete encrypted file. link refuses even a racing writer.
    with tempfile.NamedTemporaryFile(dir=key.parent) as tmp:
        tmp.write(store)
        tmp.flush()
        os.fsync(tmp.fileno())
        os.link(tmp.name, key)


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
    require(not KEY.is_symlink(), "Odkaz místo klíče není povolen.")
    create = not KEY.exists()
    require(not create or not any((DOWNLOADS / name).exists() for name in
            ("Spanelska-backup.p12", "Spanelska-restore.p12")), "Nejdřív prověřte existující zálohu.")
    require(not create or (not pin and not existing), "Nejdřív obnovte původní klíč ze zálohy.")
    require(pin or not existing.intersection({"SPAN_KEYSTORE_BASE64", "SPAN_STORE_PASSWORD"}),
            "Existují tajné hodnoty bez otisku. Zastavuji bez přepsání.")
    password = getpass.getpass("Heslo PKCS12 ze správce hesel (alespoň 24 znaků A-Z a-z 0-9): ")
    require(len(password) >= 24 and password.isascii() and password.isalnum(), "Nevhodný formát hesla.")
    if create:
        require(password == getpass.getpass("Zopakujte heslo: "), "Hesla se liší.")
        KEY.parent.mkdir(mode=0o700, exist_ok=True)
        create_store(KEY, password)
    data = KEY.read_bytes()
    digest = certificate(data, password)
    require(not pin or digest == pin, "Jiný certifikát. Zastavuji bez přepsání.")
    print("Veřejný otisk SHA-256:", digest)
    backup = DOWNLOADS / "Spanelska-backup.p12"
    restored = DOWNLOADS / "Spanelska-restore.p12"
    if not backup.exists():
        with backup.open("xb") as file:
            file.write(data)
    require(backup.read_bytes() == data, "V Downloads je jiná záloha.")
    input("Uložte zálohu mimo telefon a GitHub. Obnovte ji jako Spanelska-restore.p12 do Downloads a stiskněte Enter. ")
    require(restored.is_file() and restored.read_bytes() == data and
            certificate(restored.read_bytes(), password) == digest, "Obnova selhala. Žádné tajné hodnoty nebyly odeslány.")
    check_environment()
    options = ["--repo", REPO, "--env", ENV]
    if not pin:
        gh("variable", "set", "SPAN_CERT_SHA256", *options, "--body", digest)
    gh("secret", "set", "SPAN_KEYSTORE_BASE64", *options, data=base64.b64encode(data))
    gh("secret", "set", "SPAN_STORE_PASSWORD", *options, data=password.encode())
    print("Hotovo. Odstraňte obě kopie z Downloads. Zálohu mimo telefon uschovejte.")


if __name__ == "__main__":
    main()
