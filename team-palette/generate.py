"""Extract team colors from the Android assets and export ready-to-use gradients."""

import colorsys
import math
import re
import sys
from dataclasses import dataclass
from pathlib import Path

from PIL import Image

from paths import LOGOS_DIR, TEAMS_JSON, write_json

SAMPLE_SIZE = 192
PALETTE_SIZE = 16
MIN_ALPHA = 192
MIN_SHARE = 0.006
DARK_BASE = (20, 17, 28)
TEXT_COLOR = (198, 198, 198)
MIN_CONTRAST = 4.5
SUPPORTED_EXTENSIONS = {".png", ".webp", ".jpg", ".jpeg"}
RGB = tuple[int, int, int]


def mix(first: RGB, second: RGB, amount: float) -> RGB:
    return tuple(round(a * (1 - amount) + b * amount) for a, b in zip(first, second))


def to_hex(color: RGB) -> str:
    return "#" + "".join(f"{channel:02X}" for channel in color)


def luminance(color: RGB) -> float:
    def linear(channel: int) -> float:
        value = channel / 255
        return value / 12.92 if value <= 0.04045 else ((value + 0.055) / 1.055) ** 2.4
    return sum(weight * linear(channel) for weight, channel in zip((0.2126, 0.7152, 0.0722), color))


def contrast(first: RGB, second: RGB) -> float:
    low, high = sorted((luminance(first), luminance(second)))
    return (high + 0.05) / (low + 0.05)


def color_distance(first: RGB, second: RGB) -> float:
    return math.sqrt(sum((a - b) ** 2 for a, b in zip(first, second))) / (255 * math.sqrt(3))


@dataclass(frozen=True)
class Swatch:
    color: RGB
    share: float

    @property
    def hsv(self) -> tuple[float, float, float]:
        return colorsys.rgb_to_hsv(*(value / 255 for value in self.color))

    @property
    def score(self) -> float:
        _, saturation, value = self.hsv
        return self.share ** 0.6 * (0.55 + saturation) * (0.6 + 0.4 * min(value / 0.5, 1))


def extract_swatches(path: Path) -> list[Swatch]:
    with Image.open(path) as source:
        sample = source.convert("RGBA")
    sample.thumbnail((SAMPLE_SIZE, SAMPLE_SIZE), Image.Resampling.LANCZOS)
    pixels = [(red, green, blue) for red, green, blue, alpha in sample.get_flattened_data() if alpha >= MIN_ALPHA]
    if not pixels:
        raise ValueError(f"{path.name}: no sufficiently opaque pixels")
    foreground = Image.new("RGB", (len(pixels), 1))
    foreground.putdata(pixels)
    reduced = foreground.quantize(colors=PALETTE_SIZE, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE)
    palette = reduced.getpalette()
    counts = reduced.getcolors(maxcolors=PALETTE_SIZE)
    swatches = [Swatch(tuple(palette[index * 3:index * 3 + 3]), count / len(pixels)) for count, index in counts]
    significant = [swatch for swatch in swatches if swatch.share >= MIN_SHARE]
    return sorted(significant or swatches, key=lambda swatch: (-swatch.share, swatch.color))


def select_colors(swatches: list[Swatch]) -> tuple[RGB, RGB]:
    chromatic = [swatch for swatch in swatches if swatch.hsv[1] >= 0.25 and swatch.hsv[2] >= 0.12]
    if not chromatic:
        primary = min(swatches, key=lambda swatch: luminance(swatch.color)).color
        secondary = max(swatches, key=lambda swatch: luminance(swatch.color)).color
    else:
        primary_swatch = max(chromatic, key=lambda swatch: (swatch.score, swatch.color))
        primary = primary_swatch.color
        primary_hue = primary_swatch.hsv[0]
        alternatives = []
        for swatch in chromatic:
            hue_delta = abs(primary_hue - swatch.hsv[0])
            hue_distance = min(hue_delta, 1 - hue_delta)
            if hue_distance >= 0.10 and color_distance(primary, swatch.color) >= 0.20:
                alternatives.append(swatch)
        if alternatives:
            secondary = max(alternatives, key=lambda swatch: (
                swatch.score * (0.5 + color_distance(primary, swatch.color)), swatch.color
            )).color
        else:
            neutrals = [swatch for swatch in swatches if swatch.hsv[1] < 0.25]
            secondary = max(neutrals, key=lambda swatch: (
                swatch.share ** 0.6 * color_distance(primary, swatch.color), swatch.color
            )).color if neutrals else primary
    if color_distance(primary, secondary) < 0.15:
        target = DARK_BASE if luminance(primary) > 0.5 else (255, 255, 255)
        secondary = mix(primary, target, 0.4)
    return primary, secondary


def readable_background(color: RGB) -> RGB:
    for _ in range(40):
        if contrast(color, TEXT_COLOR) >= MIN_CONTRAST:
            return color
        color = mix(color, DARK_BASE, 0.1)
    raise ValueError("Could not produce a readable gradient stop")


def make_gradient(primary: RGB, secondary: RGB) -> list[RGB]:
    return [
        readable_background(mix(primary, DARK_BASE, 0.50)),
        readable_background(mix(mix(primary, secondary, 0.5), DARK_BASE, 0.90)),
        readable_background(mix(secondary, DARK_BASE, 0.50)),
    ]


def analyze_logo(path: Path) -> dict:
    primary, secondary = select_colors(extract_swatches(path))
    return {
        "primaryColor": to_hex(primary),
        "secondaryColor": to_hex(secondary),
        "gradientColors": [to_hex(color) for color in make_gradient(primary, secondary)],
        "logoPath": f"team_logos/{path.name}",
    }


def generate() -> dict:
    if not LOGOS_DIR.is_dir():
        raise ValueError(f"Logo directory does not exist: {LOGOS_DIR}")
    logos = sorted(path for path in LOGOS_DIR.iterdir() if path.is_file() and path.suffix.lower() in SUPPORTED_EXTENSIONS)
    if not logos:
        raise ValueError(f"No supported images found in {LOGOS_DIR}")
    teams = {}
    for path in logos:
        code = path.stem.upper()
        if not re.fullmatch(r"[A-Z0-9_]+", code):
            raise ValueError(f"Invalid team code in file name: {path.name}")
        if code in teams:
            raise ValueError(f"Several images have the same team code: {code}")
        teams[code] = analyze_logo(path)
    return teams


def main() -> None:
    teams = generate()
    write_json(TEAMS_JSON, teams)
    for code, colors in teams.items():
        print(f"{code}: {colors['primaryColor']}  {colors['secondaryColor']}  {' -> '.join(colors['gradientColors'])}")
    print(f"Saved {len(teams)} teams to {TEAMS_JSON}")


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError) as error:
        print(f"ERROR: {error}", file=sys.stderr)
        sys.exit(1)
