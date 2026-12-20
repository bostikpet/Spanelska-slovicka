"""One-time owner setup on Android/Termux. Never run on a CI runner."""
import base64
import getpass
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import shutil
import stat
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
    write_new(key, store, private=True)


def write_new(path, data, *, private=False):
    """Exclusive creation, including on Android builds without hard links."""
    try:
        fd = os.open(path, os.O_CREAT | os.O_EXCL | os.O_WRONLY, 0o600)
    except FileExistsError:
        raise SystemExit("Soubor již existuje. Nebyl přepsán.") from None
    created = None
    try:
        try:
            created = os.fstat(fd)
            if private:
                require(stat.S_IMODE(created.st_mode) == 0o600, "Neplatná práva souboru klíče.")
            remaining = memoryview(data)
            while remaining:
                n = os.write(fd, remaining)
                if n <= 0:
                    raise OSError("Neúplný zápis")
                remaining = remaining[n:]
            os.fsync(fd)
        finally:
            os.close(fd)
        require(path.read_bytes() == data, "Kontrola zápisu selhala.")
    except BaseException:
        # Never remove a pre-existing file or a replacement at this path.
        if created is not None and os.path.lexists(path) and os.path.samestat(created, path.lstat()):
            path.unlink()
        raise


def remote_state():
    def entries(kind):
        result = api(ROOT + "/" + kind + "?per_page=100")
        require(result["total_count"] == len(result[kind]), "Neúplný seznam GitHubu, zastavuji.")
        return result[kind]

    names = {s["name"] for s in entries("secrets")}
    pins = {v["name"]: v["value"] for v in entries("variables")}
    return names, pins.get("SPAN_CERT_SHA256")


def main():
    os.umask(0o077)
    warnings.simplefilter("error", getpass.GetPassWarning)
    require(sys.stdin.isatty() and not os.getenv("CI"), "Použijte soukromý terminál.")
    for name in ("GH_DEBUG", "DEBUG", "GH_TOKEN", "GITHUB_TOKEN"):
        os.environ.pop(name, None)
    os.environ["GH_HOST"] = "github.com"
    for tool in ("gh", "openssl"):
        require(shutil.which(tool), "Chybí nástroj " + tool)
    require(DOWNLOADS.is_dir() and os.access(DOWNLOADS, os.W_OK | os.R_OK),
            "Povolte Termuxu přístup do Downloads přes termux-setup-storage.")
    backup = DOWNLOADS / "Spanelska-backup.p12"
    restored = DOWNLOADS / "Spanelska-restore.p12"
    require(not KEY.parent.is_symlink(), "Adresář klíče nesmí být odkaz.")
    for path in (KEY, backup, restored):
        require(not os.path.lexists(path) or (not path.is_symlink() and path.is_file()),
                "Neočekávaný typ souboru " + path.name)
    create = not KEY.exists()
    if create:
        require(not backup.exists() and not restored.exists(), "Nejdřív prověřte existující zálohu.")
        require(not KEY.parent.exists() or not any(KEY.parent.iterdir()),
                "V .spanelska zůstaly soubory. Před vytvořením klíče ověřte jejich původ.")
    else:
        require(KEY.stat().st_size > 0, "Prázdný release.p12 po přerušení. Soubor ponechán.")
        require(stat.S_IMODE(KEY.stat().st_mode) == 0o600, "Zkontrolujte práva 0600 u release.p12.")
    check_environment()
    existing, pin = remote_state()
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
    if not backup.exists():
        write_new(backup, data)
    require(backup.read_bytes() == data, "V Downloads je jiná záloha.")
    input("Uložte zálohu mimo telefon a GitHub. Obnovte ji jako Spanelska-restore.p12 do Downloads a stiskněte Enter. ")
    require(restored.is_file() and not restored.is_symlink() and
            not os.path.samefile(backup, restored) and restored.read_bytes() == data and
            KEY.read_bytes() == data, "Obnova selhala. Žádné tajné hodnoty nebyly odeslány.")
    check_environment()
    require(remote_state() == (existing, pin), "Nastavení GitHubu se změnilo. Spusťte znovu.")
    options = ["--repo", REPO, "--env", ENV]
    if not pin:
        gh("variable", "set", "SPAN_CERT_SHA256", *options, "--body", digest)
    gh("secret", "set", "SPAN_KEYSTORE_BASE64", *options, data=base64.b64encode(data))
    gh("secret", "set", "SPAN_STORE_PASSWORD", *options, data=password.encode())
    names, saved = remote_state()
    require(saved == digest and {"SPAN_KEYSTORE_BASE64", "SPAN_STORE_PASSWORD"} <= names,
            "Zápis na GitHub se nepodařilo potvrdit. Zachovejte klíč i zálohu.")
    print("Hotovo. Odstraňte obě kopie z Downloads. Zálohu mimo telefon uschovejte.")


if __name__ == "__main__":
    try:
        main()
    except (OSError, EOFError, KeyboardInterrupt) as error:
        sys.exit(f"Nastavení přerušeno ({type(error).__name__}). Zachovejte klíč i zálohu.")
