#!/usr/bin/env python3
"""Verify pinned artwork, readable offline notices, and optional APK asset identity."""
import argparse
from collections import Counter
import hashlib
import html
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import zipfile
from release_version import release_version

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app/src/main/assets"
ART_COMMIT = "f6b24bb174ddf1ae3a2db0539b4daf992beec529"
CATALOG_COUNTS = {"characters": 128, "weapons": 243}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", type=Path)
    args = parser.parse_args()
    version_name, version_code = release_version(ROOT)
    manifest = json.loads((ROOT / "third-party/art-sources.json").read_text())
    assert manifest["sourceCommit"] == ART_COMMIT, "Update the verified artwork revision explicitly"
    counts, image_bytes = {}, 0
    expected_art = set()
    for group in ("characters", "weapons"):
        entries = manifest["catalog"][group]["matched"]
        counts[group] = len(entries)
        assert counts[group] == CATALOG_COUNTS[group], f"Unexpected {group} catalog count"
        for entry in entries:
            extension = entry.get("format", "png")
            assert extension in ("png", "webp"), entry["id"]
            assert re.fullmatch(r"[a-z0-9_-]+", entry["id"]), "Unsafe artwork ID"
            assert re.fullmatch(r"[a-z0-9_.-]+", entry["file"]), "Unsafe upstream filename"
            expected_url = f"https://raw.githubusercontent.com/MadeBaruna/paimon-moe/{ART_COMMIT}/static/images/{group}/{entry['file']}"
            assert entry["url"] == expected_url, entry["id"]
            path = ASSETS / "art" / group / (entry["id"] + "." + extension)
            assert path not in expected_art, f"Duplicate artwork: {entry['id']}"
            expected_art.add(path)
            data = path.read_bytes()
            assert len(data) == entry["bytes"], entry["id"]
            assert hashlib.sha1(f"blob {len(data)}\0".encode() + data).hexdigest() == entry["gitBlobSha"], entry["id"]
            valid_format = data.startswith(b"\x89PNG\r\n\x1a\n") if extension == "png" else data[:4] == b"RIFF" and data[8:12] == b"WEBP"
            assert valid_format, entry["id"]
            image_bytes += len(data)
    assert {path for path in (ASSETS / "art").rglob("*") if path.is_file()} == expected_art, "Unlisted or missing artwork"
    page = (ASSETS / "index.html").read_text()
    assert 'id="credits-panel"' in page
    notices = ["PAIMON-MOE-LICENSE.txt", "GENSHIN-PY-LICENSE.txt", "ARTWORK.md"]
    for name in notices:
        source = (ROOT / "third-party" / name).read_bytes()
        assert (ASSETS / "licenses" / name).read_bytes() == source, name
        if name.endswith("LICENSE.txt"):
            assert html.escape(source.decode()) in page, f"Readable notice missing: {name}"
    files = [file for file in ASSETS.rglob("*") if file.is_file()]
    result = {"result": "PASS", "appVersion": version_name, "versionCode": version_code, "releaseMetadataVerified": True, "images": counts, "imageBytes": image_bytes, "offlineNotices": len(notices), "sourceAssets": len(files), "apkVerified": False}
    if args.apk:
        sdk = Path(os.environ.get("ANDROID_SDK_ROOT", os.environ.get("ANDROID_HOME", "")))
        aapt = shutil.which("aapt2") or str(sdk / "build-tools/35.0.0/aapt2")
        if not Path(aapt).is_file():
            raise SystemExit("Set ANDROID_SDK_ROOT to an SDK with build-tools 35.0.0, or put aapt2 on PATH, to verify the APK release metadata.")
        badging = subprocess.check_output([aapt, "dump", "badging", str(args.apk)], text=True)
        package = re.search(r"^package: name='([^']+)' versionCode='([0-9]+)' versionName='([^']+)'", badging, re.MULTILINE)
        assert package and package.groups() == ("com.wishkeep.app", str(version_code), version_name), "APK manifest release differs from the bundled interface/build version"
        result["apkManifestVerified"] = True
        with zipfile.ZipFile(args.apk) as archive:
            duplicates = [name for name, count in Counter(archive.namelist()).items() if count > 1]
            assert not duplicates, f"Duplicate APK paths: {duplicates}"
            expected = {"assets/" + file.relative_to(ASSETS).as_posix(): file for file in files}
            packaged = {name for name in archive.namelist() if name.startswith("assets/") and not name.endswith("/")}
            assert packaged == set(expected), "APK asset inventory differs from source"
            for name, file in expected.items():
                assert archive.read(name) == file.read_bytes(), name
        result["apkVerified"] = True
        result["apkSha256"] = hashlib.sha256(args.apk.read_bytes()).hexdigest()
    print(json.dumps(result, indent=2))


if __name__ == "__main__":
    main()
