"""Download official vector logos and keep one transparent WebP per NBA team."""

import hashlib
import io
import json
import sys
import time
from concurrent.futures import ThreadPoolExecutor
from urllib.request import Request, urlopen

import resvg_py
from PIL import Image

from paths import LOGOS_DIR, PROJECT_DIR, write_json

CANVAS_SIZE = 512
LOGO_SIZE = 480
WORKERS = 4


def fetch_svg(url: str) -> bytes:
    for attempt in range(3):
        try:
            request = Request(url, headers={"User-Agent": "NBATeamPalette/0.1"})
            with urlopen(request, timeout=30) as response:
                content = response.read(2_000_001)
            if len(content) > 2_000_000:
                raise ValueError("SVG exceeds the expected size limit")
            if b"<svg" not in content:
                raise ValueError("The response is not an SVG logo")
            return content
        except (OSError, ValueError):
            if attempt == 2:
                raise
            time.sleep(attempt + 1)
    raise RuntimeError("Download did not return an SVG")


def prepare_logo(svg: bytes) -> Image.Image:
    rendered = resvg_py.svg_to_bytes(svg_string=svg.decode("utf-8-sig"), width=1024)
    with Image.open(io.BytesIO(rendered)) as source:
        image = source.convert("RGBA")
    bounds = image.getchannel("A").getbbox()
    if bounds is None:
        raise ValueError("The source logo is completely transparent")
    image = image.crop(bounds)
    image.thumbnail((LOGO_SIZE, LOGO_SIZE), Image.Resampling.LANCZOS)
    canvas = Image.new("RGBA", (CANVAS_SIZE, CANVAS_SIZE))
    canvas.alpha_composite(image, ((CANVAS_SIZE - image.width) // 2, (CANVAS_SIZE - image.height) // 2))
    return canvas


def download_team(item: tuple, url_template: str) -> tuple:
    code, team = item
    destination = LOGOS_DIR / f"{code.lower()}.webp"
    source_url = url_template.format(teamId=team["teamId"])
    source_hash = None
    if not destination.exists():
        svg = fetch_svg(source_url)
        source_hash = hashlib.sha256(svg).hexdigest()
        image = prepare_logo(svg)
        image.save(destination, format="WEBP", lossless=True, method=6, exact=True)
    with Image.open(destination) as saved:
        if saved.size != (CANVAS_SIZE, CANVAS_SIZE):
            raise ValueError(f"{code}: expected a {CANVAS_SIZE}px square")
        if saved.convert("RGBA").getchannel("A").getextrema() != (0, 255):
            raise ValueError(f"{code}: the logo must have transparent and opaque pixels")
    asset = destination.read_bytes()
    details = {
        "name": team["name"],
        "sourceUrl": source_url,
        "logoPath": f"team_logos/{destination.name}",
        "assetSha256": hashlib.sha256(asset).hexdigest(),
        "bytes": len(asset),
        "width": CANVAS_SIZE,
        "height": CANVAS_SIZE,
    }
    if source_hash:
        details["sourceSha256"] = source_hash
    return code, details


def main() -> None:
    catalog = json.loads((PROJECT_DIR / "logo_sources.json").read_text(encoding="utf-8"))
    LOGOS_DIR.mkdir(parents=True, exist_ok=True)
    with ThreadPoolExecutor(max_workers=WORKERS) as executor:
        results = dict(executor.map(
            lambda item: download_team(item, catalog["logoUrlTemplate"]),
            sorted(catalog["teams"].items()),
        ))
    manifest_path = PROJECT_DIR / "download_manifest.json"
    previous = json.loads(manifest_path.read_text(encoding="utf-8")) if manifest_path.exists() else {}
    for code, details in results.items():
        old = previous.get(code, {})
        if "sourceSha256" not in details and old.get("assetSha256") == details["assetSha256"]:
            if "sourceSha256" in old:
                details["sourceSha256"] = old["sourceSha256"]
        print(f"{code}: {details['bytes']:>6} bytes  {details['sourceUrl']}")
    write_json(manifest_path, dict(sorted(results.items())))
    print(f"Saved {len(results)} logos to {LOGOS_DIR}")


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, RuntimeError) as error:
        print(f"ERROR: {error}", file=sys.stderr)
        sys.exit(1)
