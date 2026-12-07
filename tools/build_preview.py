#!/usr/bin/env python3
"""Build a small signed preview APK with the official SDK and no Maven dependencies.

Requirements: JDK 17+, Python 3.9+, Android SDK platform 35 and build-tools 35.0.0.
Usage: ANDROID_SDK_ROOT=/path/to/sdk python3 tools/build_preview.py
The preview signing key is created outside the project, under the user's .android
directory by default. Use WISHKEEP_KEYSTORE to choose a different private location.
Never commit a keystore or publish this preview as a production release.
"""
import os
import pathlib
import shutil
import subprocess
import sys
import xml.etree.ElementTree as ET
import zipfile
from release_version import release_version, write_build_config

ROOT = pathlib.Path(__file__).resolve().parents[1]
SDK = pathlib.Path(os.environ.get("ANDROID_SDK_ROOT", os.environ.get("ANDROID_HOME", ""))).expanduser()
TOOLS = SDK / "build-tools" / "35.0.0"
PLATFORM = SDK / "platforms" / "android-35" / "android.jar"
OUT = ROOT / "app" / "build" / "preview"

def run(args):
    subprocess.run([str(a) for a in args], check=True, cwd=ROOT)

def main():
    version_name, version_code = release_version(ROOT)
    if not PLATFORM.is_file() or not (TOOLS / "aapt2").is_file():
        sys.exit('Install SDK packages "platforms;android-35" and "build-tools;35.0.0", then set ANDROID_SDK_ROOT.')
    if OUT.exists():
        shutil.rmtree(OUT)
    (OUT / "generated").mkdir(parents=True)
    (OUT / "classes").mkdir()
    (OUT / "dex").mkdir()
    source = ROOT / "app" / "src" / "main"
    run([TOOLS / "aapt2", "compile", "--dir", source / "res", "-o", OUT / "resources.zip"])
    ET.register_namespace("android", "http://schemas.android.com/apk/res/android")
    manifest = ET.parse(source / "AndroidManifest.xml")
    manifest.getroot().set("package", "com.wishkeep.app")
    manifest.write(OUT / "AndroidManifest.xml", encoding="utf-8", xml_declaration=True)
    run([TOOLS / "aapt2", "link", "-o", OUT / "resources.apk", "--manifest", OUT / "AndroidManifest.xml",
         "-I", PLATFORM, "--java", OUT / "generated", "--min-sdk-version", "26", "--target-sdk-version", "35",
         "--version-code", version_code, "--version-name", version_name, "-A", source / "assets", OUT / "resources.zip"])
    write_build_config(OUT / "generated", version_name, version_code)
    files = sorted((source / "java").rglob("*.java")) + sorted((OUT / "generated").rglob("*.java"))
    compiler = ["javac"] if shutil.which("javac") else ["java", "-m", "jdk.compiler/com.sun.tools.javac.Main"]
    run(compiler + ["-encoding", "UTF-8", "-source", "8", "-target", "8", "-Xlint:-options", "-bootclasspath",
                    str(PLATFORM) + os.pathsep + str(TOOLS / "core-lambda-stubs.jar"), "-d", OUT / "classes"] + files)
    with zipfile.ZipFile(OUT / "classes.jar", "w", zipfile.ZIP_DEFLATED) as jar:
        for path in sorted((OUT / "classes").rglob("*.class")):
            jar.write(path, path.relative_to(OUT / "classes"))
    run([TOOLS / "d8", "--release", "--min-api", "26", "--lib", PLATFORM, "--output", OUT / "dex", OUT / "classes.jar"])
    shutil.copyfile(OUT / "resources.apk", OUT / "unsigned.apk")
    with zipfile.ZipFile(OUT / "unsigned.apk", "a", zipfile.ZIP_DEFLATED) as apk:
        for path in sorted((OUT / "dex").glob("*.dex")):
            apk.write(path, path.name)
    run([TOOLS / "zipalign", "-f", "-p", "4", OUT / "unsigned.apk", OUT / "aligned.apk"])
    keystore = pathlib.Path(os.environ.get("WISHKEEP_KEYSTORE", str(pathlib.Path.home() / ".android" / "wishkeep-preview.keystore"))).expanduser()
    keystore.parent.mkdir(parents=True, exist_ok=True)
    if not keystore.exists():
        run(["keytool", "-genkeypair", "-keystore", keystore, "-storepass", "android", "-keypass", "android",
             "-alias", "wishkeep-preview", "-keyalg", "RSA", "-keysize", "2048", "-validity", "10000",
             "-dname", "CN=Wishkeep Preview, O=Personal Project, C=LK"])
        keystore.chmod(0o600)
    output = OUT / f"Wishkeep-v{version_name}-preview.apk"
    run([TOOLS / "apksigner", "sign", "--ks", keystore, "--ks-key-alias", "wishkeep-preview", "--ks-pass", "pass:android",
         "--key-pass", "pass:android", "--out", output, OUT / "aligned.apk"])
    run([TOOLS / "apksigner", "verify", "--verbose", "--print-certs", output])
    print(f"\nBuilt {output} ({output.stat().st_size:,} bytes)")

if __name__ == "__main__":
    main()
