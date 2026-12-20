"""Integration check with a disposable identity and no GitHub credentials."""
import base64
import hashlib
import os
from pathlib import Path
import secrets
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "tools"))
import setup_signing as setup


class SigningTest(unittest.TestCase):
    def test_owner_setup_and_android(self):
        with tempfile.TemporaryDirectory() as work:
            folder = Path(work)
            key = folder / "private/release.p12"
            password = secrets.token_hex(18)
            backup = folder / "Spanelska-backup.p12"
            restored = folder / "Spanelska-restore.p12"
            with patch.multiple(setup, KEY=key, DOWNLOADS=folder), \
                    patch.dict(os.environ, {"CI": ""}), patch("sys.stdin.isatty", return_value=True), \
                    patch("getpass.getpass", return_value=password), \
                    patch.object(setup, "check_environment"), \
                    patch.object(setup, "api", return_value={"secrets": [], "variables": []}), \
                    patch.object(setup, "gh") as upload, patch("builtins.input"):
                restored.write_bytes(b"bad")
                with self.assertRaises(SystemExit):
                    setup.main()
                self.assertFalse(key.exists())
                restored.unlink()
                with self.assertRaisesRegex(SystemExit, "Obnova selhala"):
                    setup.main()
                self.assertFalse(upload.called)
                data = key.read_bytes()
                with self.assertRaises(SystemExit):
                    setup.create_store(key, password)
                with self.assertRaises(SystemExit):
                    setup.certificate(data, password + "x")
                restored.write_bytes(backup.read_bytes())
                setup.main()
                self.assertTrue(key.read_bytes() == data)
                self.assertTrue(upload.call_args_list[1].kwargs["data"] == base64.b64encode(data))
                self.assertTrue(upload.call_args_list[2].kwargs["data"] == password.encode())
                digest = upload.call_args_list[0].args[-1]

            env = dict(os.environ, TEST_PASS=password)
            der = subprocess.check_output(["keytool", "-exportcert", "-keystore", str(key),
                "-alias", "spanelska", "-storepass:env", "TEST_PASS"], env=env)
            self.assertEqual(hashlib.sha256(der).hexdigest(), digest)
            signer = Path(os.environ["ANDROID_HOME"]) / "build-tools/35.0.0/apksigner"
            signed = folder / "test.apk"
            subprocess.run([signer, "sign", "--ks", key, "--ks-key-alias", "spanelska",
                "--ks-pass", "env:TEST_PASS", "--key-pass", "env:TEST_PASS",
                "--out", signed, os.environ["TEST_APK"]], env=env, check=True)
            result = subprocess.check_output([signer, "verify", "--print-certs", signed], text=True)
            self.assertIn("Signer #1 certificate SHA-256 digest: " + digest, result.splitlines())


if __name__ == "__main__":
    unittest.main()
