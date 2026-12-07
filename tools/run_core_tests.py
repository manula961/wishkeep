#!/usr/bin/env python3
"""Run synthetic backend regressions. Requires JDK17+, Android SDK35, and Python3.

The only desktop test dependency is the reference org.json implementation.
It is downloaded from Maven Central with a pinned SHA256 unless --json-jar is supplied.
Android itself already supplies org.json; this JAR is never bundled in the APK.
"""
import argparse
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import urllib.request
from release_version import release_version, write_build_config

PROJECT = Path(__file__).resolve().parents[1]
JSON_URL = "https://repo.maven.apache.org/maven2/org/json/json/20250107/json-20250107.jar"
JSON_SHA256 = "85d4c1ab192d3117fd02c7fff1ec0fe63ade45cf56def7fe950ef060cf06e99f"
NAMES = ["WishRecord", "PityCalculator", "HistoryLink", "TokenVault", "WishStore",
         "WishClient", "WishRepository", "UigfCodec", "WishIdentity", "PreferenceWrites"]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--sdk", default=os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT"))
    parser.add_argument("--json-jar", type=Path)
    parser.add_argument("--export-fixture", type=Path, help="Write the synthetic UIGF roundtrip fixture for schema validation")
    args = parser.parse_args()
    if not args.sdk:
        parser.error("Pass --sdk or set ANDROID_HOME to an Android SDK with platform35 installed.")
    android = Path(args.sdk) / "platforms" / "android-35" / "android.jar"
    if not android.is_file():
        parser.error(f"Missing {android}")
    java = shutil.which("java")
    if not java:
        parser.error("Java17+ is required.")
    with tempfile.TemporaryDirectory(prefix="wishkeep-tests-") as tmp:
        temp = Path(tmp)
        jar = args.json_jar or temp / "json.jar"
        if args.json_jar is None:
            with urllib.request.urlopen(JSON_URL, timeout=30) as response:
                jar.write_bytes(response.read())
        if hashlib.sha256(jar.read_bytes()).hexdigest() != JSON_SHA256:
            raise SystemExit("org.json test dependency failed checksum verification.")
        classes = temp / "classes"
        classes.mkdir()
        source = PROJECT / "app" / "src" / "main" / "java" / "com" / "wishkeep" / "app"
        build_config = write_build_config(temp / "generated", *release_version(PROJECT))
        compiler = [shutil.which("javac")] if shutil.which("javac") else [java, "-m", "jdk.compiler/com.sun.tools.javac.Main"]
        subprocess.run(compiler + ["-source", "17", "-target", "17", "-cp", os.pathsep.join([str(android), str(jar)]),
                       "-d", str(classes)] + [str(source / (name + ".java")) for name in NAMES]
                       + [str(build_config), str(PROJECT / "tools" / "tests" / "CoreTests.java")], check=True)
        command = [java, "-cp", os.pathsep.join([str(classes), str(jar)]), "com.wishkeep.app.CoreTests"]
        if args.export_fixture:
            args.export_fixture.parent.mkdir(parents=True, exist_ok=True)
            command.append(str(args.export_fixture.resolve()))
        subprocess.run(command, check=True)


if __name__ == "__main__":
    main()
