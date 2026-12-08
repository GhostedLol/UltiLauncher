"""Files: sanitising names, the phone-to-PC inbox and the PC-to-phone outbox."""

import re
import threading
import uuid
from dataclasses import dataclass
from pathlib import Path
from typing import BinaryIO

MAX_UPLOAD_BYTES = 2 * 1024**3
_RESERVED = {
    "CON",
    "PRN",
    "AUX",
    "NUL",
    *(f"COM{i}" for i in range(1, 10)),
    *(f"LPT{i}" for i in range(1, 10)),
}
_BAD_CHARS = re.compile(r'[\x00-\x1f<>:"/\\|?*]')


def sanitize_filename(name: str | None) -> str:
    """A safe single path component for Windows and Linux, never empty."""
    base = (name or "").replace("\\", "/").split("/")[-1]
    base = _BAD_CHARS.sub("_", base).strip().strip(".")
    if not base:
        return "file"
    if base.split(".")[0].upper() in _RESERVED:
        base = f"_{base}"
    if len(base) > 120:
        stem, dot, ext = base.rpartition(".")
        base = stem[:100] + dot + ext[:15] if dot and len(ext) <= 15 else base[:120]
    return base


def unique_path(directory: Path, name: str) -> Path:
    """directory/name, or directory/'name (2).ext' if taken."""
    candidate = directory / name
    stem, dot, ext = name.rpartition(".") if "." in name else (name, "", "")
    n = 2
    while candidate.exists():
        candidate = directory / f"{stem} ({n}){dot}{ext}"
        n += 1
    return candidate


@dataclass
class QueuedFile:
    id: str
    name: str
    path: Path
    size: int


class Outbox:
    """Files the PC wants the phone to fetch. In memory: lost on restart, by design."""

    def __init__(self) -> None:
        self._items: dict[str, QueuedFile] = {}
        self._lock = threading.Lock()

    def add(self, path: Path) -> QueuedFile:
        item = QueuedFile(
            uuid.uuid4().hex[:10], sanitize_filename(path.name), path, path.stat().st_size
        )
        with self._lock:
            self._items[item.id] = item
        return item

    def list(self) -> list[QueuedFile]:
        with self._lock:
            return [i for i in self._items.values() if i.path.exists()]

    def get(self, file_id: str) -> QueuedFile | None:
        with self._lock:
            item = self._items.get(file_id)
        return item if item and item.path.exists() else None

    def remove(self, file_id: str) -> bool:
        with self._lock:
            return self._items.pop(file_id, None) is not None


class TooLarge(Exception):
    pass


def save_stream(source: BinaryIO, destination: Path, limit: int) -> int:
    """Copy a binary file object to `destination`, aborting past `limit` bytes."""
    written = 0
    try:
        with destination.open("wb") as out:
            while chunk := source.read(1024 * 1024):
                written += len(chunk)
                if written > limit:
                    raise TooLarge
                out.write(chunk)
    except BaseException:
        destination.unlink(missing_ok=True)
        raise
    return written
