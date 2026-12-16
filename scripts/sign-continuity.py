#!/usr/bin/python3
"""Create or use the local Continuity release key with the desktop Secret Service."""
import argparse
import getpass
import os
from pathlib import Path
import secrets
import shutil
import subprocess
import tempfile

import gi

gi.require_version("Secret", "1")
from gi.repository import Secret

alias = "continuity-release"
key_dir = Path.home() / ".local/share/continuity/signing"
keystore = key_dir / "continuity-release.p12"
schema = Secret.Schema.new("io.github.hyperstown.continuity.Signing", Secret.SchemaFlags.NONE,
                           {"alias": Secret.SchemaAttributeType.STRING})
attributes = {"alias": alias}


def initialize():
    if keystore.exists() or Secret.password_lookup_sync(schema, attributes, None) is not None:
        raise SystemExit("A Continuity signing identity already exists. Restore its matching key and password to use it.")
    key_dir.mkdir(parents=True, mode=0o700, exist_ok=True)
    password = secrets.token_urlsafe(48)
    with tempfile.TemporaryDirectory(dir=key_dir) as temporary:
        candidate = Path(temporary) / "new.p12"
        subprocess.run(["keytool", "-J-Xmx64m", "-genkeypair", "-keystore", candidate, "-storetype", "PKCS12",
                        "-storepass:env", "CONTINUITY_SIGNING_PASS", "-alias", alias, "-keyalg", "RSA",
                        "-keysize", "3072", "-validity", "15000", "-dname", "CN=Continuity Android, OU=Continuity"],
                       env={**os.environ, "CONTINUITY_SIGNING_PASS": password}, check=True)
        os.link(candidate, keystore)
        try:
            if not Secret.password_store_sync(schema, attributes, Secret.COLLECTION_DEFAULT,
                                              "Continuity Android release signing", password, None):
                raise RuntimeError("The keyring could not store the password.")
        except Exception:
            keystore.unlink()
            raise
    print(f"Release keystore: {keystore}")


def sign(source, destination):
    password = Secret.password_lookup_sync(schema, attributes, None)
    if not password or not keystore.is_file():
        raise SystemExit("Restore the release keystore and unlock its password in the desktop keyring.")
    signer = shutil.which("apksigner")
    if not signer:
        sdk = Path(os.environ.get("ANDROID_HOME", Path.home() / "Android/Sdk"))
        candidates = [p for p in (sdk / "build-tools").glob("*/apksigner")
                      if all(part.isdigit() for part in p.parent.name.split("."))]
        signer = max(candidates, key=lambda p: tuple(map(int, p.parent.name.split("."))), default=None)
    if not signer:
        raise SystemExit("Install Android SDK Build Tools or put apksigner on PATH.")
    if source.resolve() == destination.resolve():
        raise SystemExit("Choose a separate output file for the signed APK.")
    with tempfile.TemporaryDirectory(dir=destination.parent) as tmp:
        output = Path(tmp) / destination.name
        subprocess.run([signer, "sign", "--ks", keystore, "--ks-key-alias", alias,
                        "--ks-pass", "env:CONTINUITY_SIGNING_PASS", "--v4-signing-enabled", "false",
                        "--out", output, source], env={**os.environ, "CONTINUITY_SIGNING_PASS": password},
                       check=True)
        subprocess.run([signer, "verify", "--min-sdk-version", "23", "--print-certs", output], check=True)
        os.replace(output, destination)


def restore(source):
    """Install a backed-up keystore and put its password back into the desktop keyring."""
    if keystore.exists() or Secret.password_lookup_sync(schema, attributes, None) is not None:
        raise SystemExit("A Continuity signing identity already exists here. Move it aside before restoring.")
    if not source.is_file():
        raise SystemExit(f"{source} is not a file.")
    password = getpass.getpass("Password of the backed-up keystore: ")
    environment = {**os.environ, "CONTINUITY_SIGNING_PASS": password}
    listing = subprocess.run(["keytool", "-J-Xmx64m", "-list", "-v", "-keystore", source, "-storetype", "PKCS12",
                              "-storepass:env", "CONTINUITY_SIGNING_PASS", "-alias", alias],
                             env=environment, capture_output=True, text=True)
    if listing.returncode != 0:
        raise SystemExit(f"The password does not open {source}, or it holds no {alias} key.")
    key_dir.mkdir(parents=True, mode=0o700, exist_ok=True)
    shutil.copyfile(source, keystore)
    os.chmod(keystore, 0o600)
    try:
        if not Secret.password_store_sync(schema, attributes, Secret.COLLECTION_DEFAULT,
                                          "Continuity Android release signing", password, None):
            raise RuntimeError("The keyring could not store the password.")
    except Exception:
        keystore.unlink()
        raise
    for line in listing.stdout.splitlines():
        if line.strip().startswith("SHA256:"):
            print("Restored certificate", line.strip())
    print(f"Release keystore: {keystore}")


if __name__ == "__main__":
    os.umask(0o077)
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="action", required=True)
    commands.add_parser("init")
    signing = commands.add_parser("sign")
    signing.add_argument("unsigned", type=Path)
    signing.add_argument("output", type=Path)
    restoring = commands.add_parser("restore", help="install a backed-up keystore and its password")
    restoring.add_argument("backup", type=Path)
    args = parser.parse_args()
    if args.action == "init":
        initialize()
    elif args.action == "restore":
        restore(args.backup)
    else:
        sign(args.unsigned, args.output)
