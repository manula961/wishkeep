#!/usr/bin/env python3
"""Run deterministic reminder calendar/resin regressions with a local JDK; no downloads."""
from pathlib import Path
import shutil
import subprocess
import tempfile

PROJECT = Path(__file__).resolve().parents[1]


def main():
    java = shutil.which("java")
    javac = shutil.which("javac")
    if not java:
        raise SystemExit("Install a JDK (Java 17+ recommended) to run reminder tests.")
    compiler = [javac] if javac else [java, "-m", "jdk.compiler/com.sun.tools.javac.Main"]
    with tempfile.TemporaryDirectory(prefix="wishkeep-reminder-tests-") as directory:
        subprocess.run(compiler + ["-source", "17", "-target", "17", "-d", directory,
                                   str(PROJECT / "app/src/main/java/com/wishkeep/app/ReminderRules.java"),
                                   str(PROJECT / "tools/tests/ReminderTests.java")], check=True)
        subprocess.run([java, "-cp", directory, "com.wishkeep.app.ReminderTests"], check=True)


if __name__ == "__main__":
    main()
