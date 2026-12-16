"""Packs template folders into .zip files and writes the community catalog (templates.json).

The output folder can be served as-is by any static web server, so it doubles as the first
version of the website's API (see docs/API.md):

    python tools/build_catalog.py                       # examples/templates -> examples/catalog
    python tools/build_catalog.py <templates dir> <out dir> [--base-url https://site/launcher/]

Each template is validated with the same rules the launcher applies when installing.
"""
import argparse
import hashlib
import json
import re
import shutil
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ID_RE = re.compile(r"^[a-z0-9][a-z0-9._-]{0,63}$")
ALLOWED = {".json", ".png", ".jpg", ".jpeg", ".webp", ".ttf", ".otf", ".txt", ".md"}
# The ids of the templates included in the app are reserved.
BUILT_IN = ROOT / "app" / "src" / "main" / "assets" / "templates"
RESERVED = {p.name for p in BUILT_IN.iterdir() if p.is_dir()} if BUILT_IN.is_dir() else set()
MAX_TOTAL = 25 * 1024 * 1024
MAX_FILE = 12 * 1024 * 1024
MAX_FILES = 300
FORMAT = 1


def validate(folder: Path) -> dict:
    meta_path = folder / "template.json"
    if not meta_path.is_file():
        raise ValueError("template.json not found")
    meta = json.loads(meta_path.read_text(encoding="utf-8"))
    tid = str(meta.get("id", "")).strip().lower()
    if not ID_RE.match(tid):
        raise ValueError(f'invalid id "{tid}"')
    if tid in RESERVED:
        raise ValueError(f'id "{tid}" is reserved by a built-in template')
    if int(meta.get("format", 1)) > FORMAT:
        raise ValueError(f"format {meta.get('format')} is newer than {FORMAT}")
    files = [p for p in folder.rglob("*") if p.is_file() and not p.name.startswith(".")]
    if len(files) > MAX_FILES:
        raise ValueError("too many files")
    total = 0
    for p in files:
        if p.suffix.lower() not in ALLOWED:
            raise ValueError(f"file type not allowed: {p.relative_to(folder)}")
        size = p.stat().st_size
        if size > MAX_FILE:
            raise ValueError(f"file too large: {p.relative_to(folder)}")
        total += size
    if total > MAX_TOTAL:
        raise ValueError("template too large (max 25 MB)")
    for key in ("preview",):
        ref = meta.get(key)
        if ref and not (folder / ref).is_file():
            raise ValueError(f"{key} file not found: {ref}")
    style = meta.get("style") or {}
    bg = style.get("background")
    if isinstance(bg, dict) and bg.get("image") and not (folder / bg["image"]).is_file():
        raise ValueError(f"background image not found: {bg['image']}")
    for key in ("font", "displayFont"):
        font = style.get(key)
        if isinstance(font, str) and font.lower().endswith((".ttf", ".otf")) and not (folder / font).is_file():
            raise ValueError(f"{key} file not found: {font}")
    meta["id"] = tid
    return meta


def pack(folder: Path, out: Path, meta: dict) -> Path:
    zip_path = out / f"{meta['id']}-{meta.get('version', '1.0.0')}.zip"
    with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_DEFLATED) as z:
        for p in sorted(folder.rglob("*")):
            if p.is_file() and not p.name.startswith("."):
                z.write(p, p.relative_to(folder).as_posix())
    return zip_path


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("src", nargs="?", default=str(ROOT / "examples" / "templates"))
    ap.add_argument("out", nargs="?", default=str(ROOT / "examples" / "catalog"))
    ap.add_argument("--base-url", default="", help="prefix for download/preview URLs (default: relative)")
    args = ap.parse_args()
    src, out = Path(args.src), Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    (out / "previews").mkdir(exist_ok=True)

    entries, failed = [], 0
    for folder in sorted(p for p in src.iterdir() if p.is_dir()):
        try:
            meta = validate(folder)
        except Exception as e:  # noqa: BLE001
            print(f"SKIP {folder.name}: {e}", file=sys.stderr)
            failed += 1
            continue
        zip_path = pack(folder, out, meta)
        data = zip_path.read_bytes()
        entry = {
            "id": meta["id"],
            "name": meta.get("name", meta["id"]),
            "author": meta.get("author", ""),
            "version": meta.get("version", "1.0.0"),
            "description": meta.get("description", ""),
            "format": int(meta.get("format", 1)),
            "download": args.base_url + zip_path.name,
            "sha256": hashlib.sha256(data).hexdigest(),
            "size": len(data),
        }
        if meta.get("preview"):
            ext = Path(meta["preview"]).suffix.lower()
            target = out / "previews" / f"{meta['id']}{ext}"
            shutil.copyfile(folder / meta["preview"], target)
            entry["preview"] = args.base_url + f"previews/{target.name}"
        entries.append(entry)
        print(f"OK   {meta['id']} {entry['version']} ({entry['size']} bytes)")

    catalog = {"format": FORMAT, "templates": entries}
    (out / "templates.json").write_text(json.dumps(catalog, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"Catalog: {out / 'templates.json'} ({len(entries)} templates)")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
