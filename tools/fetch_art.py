#!/usr/bin/env python3
"""Fetch exact pinned game thumbnails; verify size and Git blob SHA before bundling.

Artwork remains owned by HoYoverse. See third-party/ARTWORK.md.
This build helper is not used by the Android app at runtime.
"""
from concurrent.futures import ThreadPoolExecutor, as_completed
import base64
import hashlib
import json
import os
from pathlib import Path
import re
import time
import unicodedata
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
PIN = "f6b24bb174ddf1ae3a2db0539b4daf992beec529"
BASE = f"https://raw.githubusercontent.com/MadeBaruna/paimon-moe/{PIN}/static/images"


def verify(blob, entry):
    image_format = "png" if blob.startswith(b"\x89PNG\r\n\x1a\n") else "webp" if blob[:4] == b"RIFF" and blob[8:12] == b"WEBP" else None
    if image_format != entry.get("format", "png") or len(blob) != entry["bytes"]:
        raise ValueError("Image type or size does not match the source manifest.")
    digest = hashlib.sha1(f"blob {len(blob)}\0".encode() + blob).hexdigest()
    if digest != entry["gitBlobSha"]:
        raise ValueError("Image failed pinned Git blob verification.")


def fetch(group, entry):
    identifier = entry["id"]
    if not re.fullmatch(r"[a-z0-9_-]{1,100}", identifier):
        raise ValueError("Unsupported catalog asset identifier.")
    url = f"{BASE}/{group}/{identifier}.png"
    if entry["url"] != url or entry["file"] != identifier + ".png":
        raise ValueError("Asset source is outside the pinned repository path.")
    extension = entry.get("format", "png")
    if extension not in ("png", "webp"):
        raise ValueError("Unsupported image format.")
    target = ROOT / "app/src/main/assets/art" / group / (identifier + "." + extension)
    target.parent.mkdir(parents=True, exist_ok=True)
    if target.is_file():
        try:
            verify(target.read_bytes(), entry)
            return group, entry, "cached"
        except ValueError:
            pass
    failure = None
    for attempt in range(3):
        try:
            request = urllib.request.Request(url, headers={"User-Agent": "Wishkeep-asset-builder/1.1.1"})
            with urllib.request.urlopen(request, timeout=20) as response:
                blob = response.read(entry["bytes"] + 1)
            verify(blob, entry)
            partial = target.with_suffix(".part")
            partial.write_bytes(blob)
            partial.replace(target)
            return group, entry, "downloaded"
        except Exception as error:
            failure = error
            if attempt < 2:
                time.sleep(attempt + 1)
    # A CDN response can differ from the pinned blob. Retrieve the original Git
    # object as a bounded fallback instead of accepting different image bytes.
    try:
        blob_url = "https://api.github.com/repos/MadeBaruna/paimon-moe/git/blobs/" + entry["gitBlobSha"]
        request = urllib.request.Request(blob_url, headers={"User-Agent": "Wishkeep-asset-builder/1.1.1", "Accept": "application/vnd.github+json"})
        with urllib.request.urlopen(request, timeout=20) as response:
            metadata = json.loads(response.read(1500000))
        if metadata.get("encoding") != "base64":
            raise ValueError("Unexpected Git blob encoding.")
        blob = base64.b64decode(metadata["content"])
        verify(blob, entry)
        partial = target.with_suffix(".part")
        partial.write_bytes(blob)
        partial.replace(target)
        return group, entry, "downloaded from Git blob"
    except Exception as error:
        failure = error
    raise RuntimeError(f"Could not verify {group}/{identifier}: {type(failure).__name__}")


def normalized_name(name):
    name = unicodedata.normalize("NFKC", name).strip().lower().replace("’", "'").replace("‘", "'")
    return re.sub(r"\s+", " ", name)


def main():
    source = json.loads((ROOT / "third-party/art-sources.json").read_text())
    if source["sourceCommit"] != PIN:
        raise ValueError("Update this helper deliberately when changing the source commit.")
    jobs = [(group, entry) for group in ("characters", "weapons")
            for entry in source["catalog"][group]["matched"]]
    if len(jobs) != 371:
        raise ValueError("The pinned release expects 371 catalog images.")
    results = []
    workers = min(16, max(1, int(os.environ.get("WISHKEEP_ASSET_WORKERS", "6"))))
    with ThreadPoolExecutor(max_workers=workers) as pool:
        futures = [pool.submit(fetch, group, entry) for group, entry in jobs]
        for future in as_completed(futures):
            results.append(future.result())
            if len(results) % 50 == 0 or len(results) == len(jobs):
                print(f"Verified {len(results)}/{len(jobs)} images", flush=True)
    art = {"version": 1, "characters": {}, "weapons": {}, "byName": {},
           "source": {"commit": PIN, "repository": "https://github.com/MadeBaruna/paimon-moe",
                      "copyright": "Genshin Impact artwork © HoYoverse. Source: Paimon.moe."}}
    for group, entry, _ in sorted(results, key=lambda result: (result[0], result[1]["id"])):
        image = {"src": f"art/{group}/{entry['id']}.{entry.get('format', 'png')}", "name": entry["name"]}
        art[group][entry["id"]] = image
        key = normalized_name(entry["name"])
        if key in art["byName"]:
            raise ValueError("Ambiguous artwork display-name mapping.")
        art["byName"][key] = dict(image, kind="character" if group == "characters" else "weapon")
    serialized = json.dumps(art, ensure_ascii=True, separators=(",", ":"))
    text = "// Pinned game artwork mapping. See third-party/ARTWORK.md.\n(function(root){'use strict';var data=" + serialized
    text += ";if(typeof module==='object'&&module.exports)module.exports=data;if(root)root.WishkeepArt=data;})(typeof window==='object'?window:null);\n"
    (ROOT / "app/src/main/assets/art-data.js").write_text(text)
    print(f"Bundled {len(art['characters'])} character and {len(art['weapons'])} weapon images; {sum(x[1]['bytes'] for x in jobs):,} bytes.")


if __name__ == "__main__":
    main()
