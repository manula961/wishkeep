"""Read the Android release version and reject stale bundled interface metadata."""
from html.parser import HTMLParser
import json
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]
VERSION_PATTERN = r"(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)"


class ReleaseMetadata(HTMLParser):
    def __init__(self):
        super().__init__()
        self.versions = []

    def handle_starttag(self, tag, attrs):
        values = dict(attrs)
        if tag == "meta" and values.get("name") == "wishkeep-version":
            self.versions.append(values.get("content"))


def release_version(root=ROOT):
    root = Path(root)
    gradle = (root / "app/build.gradle").read_text(encoding="utf-8")
    names = re.findall(r"^\s*versionName\s+['\"]([^'\"]+)['\"]\s*$", gradle, re.MULTILINE)
    codes = re.findall(r"^\s*versionCode\s+([1-9][0-9]*)\s*$", gradle, re.MULTILINE)
    if len(names) != 1 or len(codes) != 1 or not re.fullmatch(VERSION_PATTERN, names[0]):
        raise ValueError("Declare one canonical Android versionName and positive versionCode in app/build.gradle.")
    name, code = names[0], int(codes[0])
    if code > 2147483647:
        raise ValueError("Android versionCode must fit a positive Java integer.")
    page = (root / "app/src/main/assets/index.html").read_text(encoding="utf-8")
    metadata = ReleaseMetadata()
    metadata.feed(page)
    if metadata.versions != [name]:
        raise ValueError("Bundled wishkeep-version metadata must occur once and match the Android versionName.")
    if re.findall(r'<p\s+class="app-version">WISHKEEP\s+([^<\s]+)', page) != [name]:
        raise ValueError("The app footer must display the Android release version.")
    package = json.loads((root / "package.json").read_text(encoding="utf-8"))
    lock = json.loads((root / "package-lock.json").read_text(encoding="utf-8"))
    if package.get("version") != name or lock.get("version") != name or lock.get("packages", {}).get("", {}).get("version") != name:
        raise ValueError("Package and lockfile release versions must match the Android versionName.")
    return name, code


def write_build_config(destination, name, code):
    """Supply the same release constants when compiling without Android Gradle Plugin."""
    target = Path(destination) / "com/wishkeep/app/BuildConfig.java"
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text("package com.wishkeep.app;\npublic final class BuildConfig {\n"
                      f"    public static final String VERSION_NAME = {json.dumps(name)};\n"
                      f"    public static final int VERSION_CODE = {code};\n"
                      "    private BuildConfig() { }\n}\n", encoding="utf-8")
    return target


if __name__ == "__main__":
    name, code = release_version()
    print(json.dumps({"appVersion": name, "versionCode": code, "releaseMetadataVerified": True}))
