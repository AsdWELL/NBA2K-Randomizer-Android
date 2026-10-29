"""Fixed paths shared by the offline asset tools."""

import json
import tempfile
from pathlib import Path

PROJECT_DIR = Path(__file__).resolve().parent
ANDROID_PROJECT_DIR = PROJECT_DIR.parent
ASSETS_DIR = ANDROID_PROJECT_DIR / "app" / "src" / "main" / "assets"
LOGOS_DIR = ASSETS_DIR / "team_logos"
TEAMS_JSON = ASSETS_DIR / "teams.json"
TEMP_DIR = PROJECT_DIR / ".tmp" / "scratch"


def write_json(destination: Path, data: dict) -> None:
    """Replace a complete JSON file atomically; temporary data stays on D:."""
    destination.parent.mkdir(parents=True, exist_ok=True)
    TEMP_DIR.mkdir(parents=True, exist_ok=True)
    with tempfile.NamedTemporaryFile(
        mode="w", encoding="utf-8", newline="\n", dir=TEMP_DIR, suffix=".json", delete=False
    ) as temporary:
        temporary_path = Path(temporary.name)
        json.dump(data, temporary, ensure_ascii=False, indent=2)
        temporary.write("\n")
    try:
        temporary_path.replace(destination)
    finally:
        temporary_path.unlink(missing_ok=True)
