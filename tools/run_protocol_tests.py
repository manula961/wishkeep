#!/usr/bin/env python3
"""Check AI and local companion JSON boundaries using synthetic fixtures only."""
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
    suites = [("AiProtocol", PROJECT / "server/test/AiProtocolTests.java", "AiProtocolTests"),
              ("PlannerVault", PROJECT / "tools/tests/PlannerVaultTests.java", "PlannerVaultTests"),
              ("JourneyVault", PROJECT / "tools/tests/JourneyVaultTests.java", "JourneyVaultTests"),
              ("DiagnosticsProtocol", PROJECT / "tools/tests/DiagnosticsProtocolTests.java", "DiagnosticsProtocolTests"),
              ("AccountProtocol", PROJECT / "tools/tests/AccountProtocolTests.java", "AccountProtocolTests"),
              ("ChronicleProtocol", PROJECT / "tools/tests/ChronicleProtocolTests.java", "ChronicleProtocolTests"),
              ("CompanionProtocol", PROJECT / "tools/tests/CompanionProtocolTests.java", "CompanionProtocolTests"),
              ("AccountResinRules", PROJECT / "tools/tests/AccountResinRulesTests.java", "AccountResinRulesTests"),
              ("LoginPolicy", PROJECT / "tools/tests/LoginPolicyTests.java", "LoginPolicyTests"),
              ("WishIdentity", PROJECT / "tools/tests/WishIdentityTests.java", "WishIdentityTests"),
              ("WishAutoImportPolicy", PROJECT / "tools/tests/WishAutoImportPolicyTests.java", "WishAutoImportPolicyTests"),
              ("PreferenceWrites", PROJECT / "tools/tests/PreferenceWritesTests.java", "PreferenceWritesTests")]
    with tempfile.TemporaryDirectory(prefix="wishkeep-protocol-tests-") as temporary:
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
        sources = []
        for source, test, _ in suites:
            sources.extend([str(native / (source + ".java")), str(test)])
        sources.extend([str(native / "CompanionWidgetModel.java"), str(native / "ReminderRules.java")])
        sources.append(str(PROJECT / "tools/tests/TestPreferences.java"))
        compiler = [shutil.which("javac")] if shutil.which("javac") else [java, "-m", "jdk.compiler/com.sun.tools.javac.Main"]
        subprocess.run(compiler + ["-source", "17", "-target", "17", "-cp", os.pathsep.join([str(jar), str(android)]),
                       "-d", str(classes)] + sources, check=True)
        for _, _, name in suites:
            subprocess.run([java, "-cp", os.pathsep.join([str(classes), str(jar), str(android)]),
                            "com.wishkeep.app." + name], check=True)


if __name__ == "__main__":
    main()
