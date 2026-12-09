"""Where the companion keeps its data: certificate, paired devices, queued files."""

import os
import sys
from pathlib import Path

APP_DIR_NAME = "UltiLauncherCompanion"


def data_dir() -> Path:
    """%APPDATA%\\UltiLauncherCompanion on Windows, XDG data dir elsewhere. Created on demand."""
    if sys.platform == "win32":
        base = Path(os.environ.get("APPDATA") or Path.home() / "AppData" / "Roaming")
    else:
        base = Path(os.environ.get("XDG_DATA_HOME") or Path.home() / ".local" / "share")
    path = base / APP_DIR_NAME
    path.mkdir(parents=True, exist_ok=True)
    return path


def downloads_dir() -> Path:
    """Where files from the phone land: Downloads\\UltiLauncher."""
    path = Path.home() / "Downloads" / "UltiLauncher"
    path.mkdir(parents=True, exist_ok=True)
    return path
