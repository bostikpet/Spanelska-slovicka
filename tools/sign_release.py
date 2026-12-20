"""Owner-only offline signing. Run with Python 3, JDK 17 and Android SDK 35."""
import argparse
import hashlib
import os
from pathlib import Path
import subprocess
import tempfile
import zipfile


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path, help="GitHub Actions unsigned release ZIP")
    parser.add_argument("sha256", help="expected ZIP digest from GitHub Actions")
    parser.add_argument("--keystore", type=Path, default=Path.home() / ".spanelska" / "release.p12")
    parser.add_argument("--alias", default="spanelska")
    parser.add_argument("--create", action="store_true", help="first release only")
    args = parser.parse_args()
    key = args.keystore.expanduser().resolve()
    if Path(__file__).resolve().parents[1] in key.parents:
        parser.error("Keep the key outside the repository")
    sdk = os.getenv("ANDROID_HOME") or os.getenv("ANDROID_SDK_ROOT")
    if not sdk:
        parser.error("Set ANDROID_HOME to the Android SDK directory")
    signer = Path(sdk) / "build-tools/35.0.0" / ("apksigner.bat" if os.name == "nt" else "apksigner")
    if not signer.is_file():
        parser.error("Install Android SDK Build Tools 35.0.0")
    output = args.archive.resolve().with_suffix(".apk")
    if output.exists():
        parser.error("Output already exists")
    os.umask(0o077)
    with tempfile.TemporaryDirectory() as work, args.archive.open("rb") as src:
        if hashlib.sha256(src.read()).hexdigest() != args.sha256.removeprefix("sha256:").lower():
            parser.error("Wrong artifact digest")
        apk = Path(work) / "unsigned.apk"
        with zipfile.ZipFile(src) as archive:
            apk.write_bytes(archive.read("app-release-unsigned.apk"))
        if args.create:
            if key.exists():
                parser.error("Existing key. Run without --create")
            key.parent.mkdir(mode=0o700, parents=True, exist_ok=True)
            subprocess.run(["keytool", "-genkeypair", "-keystore", str(key),
                            "-alias", args.alias, "-storetype", "PKCS12", "-keyalg", "RSA",
                            "-keysize", "3072", "-validity", "15000",
                            "-dname", "CN=Spanelska slovicka"], check=True)
            print("Back up the key and password separately:", key)
        if not key.is_file():
            parser.error("Locate your existing release key")
        signed = Path(work) / "signed.apk"
        subprocess.run([str(signer), "sign", "--ks", str(key), "--ks-key-alias",
                        args.alias, "--out", str(signed), str(apk)], check=True)
        subprocess.run([str(signer), "verify", "--verbose", "--print-certs", str(signed)], check=True)
        with output.open("xb") as dest:
            dest.write(signed.read_bytes())
        print(output, hashlib.sha256(output.read_bytes()).hexdigest())


if __name__ == "__main__":
    main()
