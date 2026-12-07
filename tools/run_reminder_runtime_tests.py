#!/usr/bin/env python3
"""Exercise the real reminder controller with injected host storage/platform doubles.

These tests do not boot Android, schedule real alarms, or display notifications.
The Android JAR supplies SharedPreferences' interface only; Context/Handler/Looper,
the scheduler and widget boundary are explicit test doubles.
"""
import argparse
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import urllib.request
from run_core_tests import JSON_URL, JSON_SHA256

PROJECT = Path(__file__).resolve().parents[1]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--sdk", default=os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT"))
    parser.add_argument("--json-jar", type=Path)
    args = parser.parse_args()
    if not args.sdk:
        parser.error("Pass --sdk or set ANDROID_HOME to an SDK with platform 35 installed.")
    android = Path(args.sdk) / "platforms/android-35/android.jar"
    if not android.is_file():
        parser.error(f"Missing {android}")
    java = shutil.which("java")
    if not java:
        parser.error("A JDK (Java 17+) is required.")
    with tempfile.TemporaryDirectory(prefix="wishkeep-reminder-runtime-") as temporary:
        temp = Path(temporary)
        jar = args.json_jar or temp / "json.jar"
        if args.json_jar is None:
            with urllib.request.urlopen(JSON_URL, timeout=30) as response:
                jar.write_bytes(response.read())
        if hashlib.sha256(jar.read_bytes()).hexdigest() != JSON_SHA256:
            raise SystemExit("org.json test dependency failed checksum verification.")
        classes = temp / "classes"
        classes.mkdir()
        native = PROJECT / "app/src/main/java/com/wishkeep/app"
        sources = [native / (name + ".java") for name in
                   ("ReminderController", "ReminderRules", "AccountResinRules", "PreferenceWrites")]
        sources.append(PROJECT / "tools/tests/TestPreferences.java")
        sources.extend(sorted((PROJECT / "tools/tests/reminder-runtime").rglob("*.java")))
        compiler = [shutil.which("javac")] if shutil.which("javac") else [java, "-m", "jdk.compiler/com.sun.tools.javac.Main"]
        subprocess.run(compiler + ["-source", "17", "-target", "17", "-cp", os.pathsep.join([str(jar), str(android)]),
                       "-d", str(classes)] + [str(source) for source in sources], check=True, timeout=60)
        subprocess.run([java, "-cp", os.pathsep.join([str(classes), str(jar), str(android)]),
                        "com.wishkeep.app.ReminderRuntimeTests"], check=True, timeout=30)


if __name__ == "__main__":
    main()
