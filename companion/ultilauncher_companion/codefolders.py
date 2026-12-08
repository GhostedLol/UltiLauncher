"""The allowlist of folders Claude Code sessions may run in (managed from the tray)."""

import json
import threading
from pathlib import Path


class FolderNotAllowed(Exception):
    pass


class CodeFolders:
    def __init__(self, path: Path) -> None:
        self._path = path
        self._lock = threading.Lock()

    def _read(self) -> list[str]:
        try:
            data = json.loads(self._path.read_text(encoding="utf-8"))
        except (OSError, ValueError):
            return []
        folders = data.get("folders") if isinstance(data, dict) else None
        return [f for f in folders if isinstance(f, str)] if isinstance(folders, list) else []

    def _write(self, folders: list[str]) -> None:
        self._path.parent.mkdir(parents=True, exist_ok=True)
        self._path.write_text(json.dumps({"folders": folders}, indent=2), encoding="utf-8")

    def list(self) -> list[str]:
        with self._lock:
            return self._read()

    def add(self, folder: str | Path) -> str:
        resolved = str(Path(folder).resolve())
        if not Path(resolved).is_dir():
            raise FolderNotAllowed("Not a folder")
        with self._lock:
            folders = self._read()
            if resolved not in folders:
                folders.append(resolved)
                self._write(folders)
        return resolved

    def remove(self, folder: str) -> bool:
        with self._lock:
            folders = self._read()
            if folder not in folders:
                return False
            folders.remove(folder)
            self._write(folders)
            return True

    def resolve_allowed(self, folder: str) -> Path:
        """The real path of [folder] if it is an existing directory inside an allowed root."""
        if not folder or "\x00" in folder:
            raise FolderNotAllowed("Folder is not allowed")
        try:
            target = Path(folder).resolve(strict=True)
        except (OSError, RuntimeError, ValueError) as exc:
            raise FolderNotAllowed("Folder does not exist") from exc
        if not target.is_dir():
            raise FolderNotAllowed("Not a folder")
        for root in self.list():
            try:
                if target.is_relative_to(Path(root).resolve()):
                    return target
            except (OSError, RuntimeError, ValueError):
                continue
        raise FolderNotAllowed("Folder is not in the allowed code folders (add it in the tray)")
