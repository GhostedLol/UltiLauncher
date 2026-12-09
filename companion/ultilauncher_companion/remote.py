"""PC remote for the phone: notes, Start-menu apps, a file browser, mouse/keyboard and screenshots.

Everything here is reached only by a paired phone (Bearer token). Each backend is injectable
so the API is tested on any OS; the real ones work on Windows and fall back quietly elsewhere.
"""

import io
import logging
import os
import string
import subprocess  # noqa: S404  (only fixed programs, never a shell)
import sys
import time
from collections.abc import Callable
from dataclasses import dataclass
from datetime import datetime
from pathlib import Path

from .files import sanitize_filename, unique_path

log = logging.getLogger(__name__)

MAX_NOTE_CHARS = 20_000
MAX_LIST_ENTRIES = 2_000
SCREENSHOT_MAX_WIDTH = 1920
MAX_TYPE_CHARS = 2_000
MOVE_LIMIT = 4_000


class RemoteUnsupported(Exception):
    pass


# --- Notes ------------------------------------------------------------------------------


class NoteBox:
    """Saves notes from the phone as text files and can open them in the default editor."""

    def __init__(self, folder: Path, opener: Callable[[Path], None] | None = None) -> None:
        self.folder = folder
        self._opener = opener or _open_path

    def save(self, text: str, title: str = "", open_after: bool = False) -> Path:
        self.folder.mkdir(parents=True, exist_ok=True)
        stamp = datetime.now().strftime("%Y-%m-%d %H.%M.%S")
        name = sanitize_filename(f"{title.strip() or 'Note'} {stamp}.txt")
        path = unique_path(self.folder, name)
        path.write_text(text, encoding="utf-8")
        if open_after:
            try:
                self._opener(path)
            except OSError:
                log.warning("could not open %s", path)
        return path


def _open_path(path: Path) -> None:
    if sys.platform == "win32":
        os.startfile(str(path))  # type: ignore[attr-defined]  # noqa: S606
    elif sys.platform == "darwin":
        subprocess.Popen(["open", str(path)])  # noqa: S603, S607
    else:
        subprocess.Popen(["xdg-open", str(path)])  # noqa: S603, S607


# --- Start-menu apps --------------------------------------------------------------------


@dataclass(frozen=True)
class PcApp:
    id: str
    name: str
    path: Path


def start_menu_dirs() -> list[Path]:
    """The all-users and current-user Start-menu Programs folders (Windows only)."""
    if sys.platform != "win32":
        return []
    dirs = []
    program_data = os.environ.get("PROGRAMDATA")
    app_data = os.environ.get("APPDATA")
    if program_data:
        dirs.append(Path(program_data) / "Microsoft" / "Windows" / "Start Menu" / "Programs")
    if app_data:
        dirs.append(Path(app_data) / "Microsoft" / "Windows" / "Start Menu" / "Programs")
    return dirs


_SKIP_WORDS = ("uninstall", "readme", "help", "documentation", "release notes", "website")


class AppLauncher:
    """Lists Start-menu shortcuts (.lnk, .url, .appref-ms) and opens one by id."""

    def __init__(
        self,
        roots: Callable[[], list[Path]] = start_menu_dirs,
        opener: Callable[[Path], None] | None = None,
    ) -> None:
        self._roots = roots
        self._opener = opener or _open_path
        self._cache: dict[str, PcApp] = {}

    @property
    def available(self) -> bool:
        return any(root.is_dir() for root in self._roots())

    def list(self) -> list[PcApp]:
        found: dict[str, PcApp] = {}
        for root in self._roots():
            if not root.is_dir():
                continue
            for path in root.rglob("*"):
                if path.suffix.lower() not in (".lnk", ".url", ".appref-ms") or not path.is_file():
                    continue
                name = path.stem.strip()
                if not name or any(word in name.lower() for word in _SKIP_WORDS):
                    continue
                key = name.lower()
                if key not in found:
                    app_id = f"{len(found):04d}-{abs(hash(str(path))) % 10**8:08d}"
                    found[key] = PcApp(app_id, name, path)
        apps = sorted(found.values(), key=lambda a: a.name.lower())
        self._cache = {a.id: a for a in apps}
        return apps

    def launch(self, app_id: str) -> PcApp | None:
        if app_id not in self._cache:
            self.list()
        app = self._cache.get(app_id)
        if app is None:
            return None
        self._opener(app.path)
        return app


# --- File browser -----------------------------------------------------------------------


@dataclass(frozen=True)
class Entry:
    name: str
    path: str
    is_dir: bool
    size: int
    modified: float


def default_roots() -> list[Path]:
    """Home folder plus every drive letter that exists (Windows), or home and / elsewhere."""
    roots = [Path.home()]
    if sys.platform == "win32":
        for letter in string.ascii_uppercase:
            drive = Path(f"{letter}:\\")
            if drive.exists():
                roots.append(drive)
    else:
        roots.append(Path("/"))
    return roots


class FileBrowser:
    """Lists folders and serves files to the paired phone. Hidden and system entries are skipped."""

    def __init__(self, roots: Callable[[], list[Path]] = default_roots) -> None:
        self._roots = roots

    def roots(self) -> list[Entry]:
        out = []
        for root in self._roots():
            label = "Home" if root == Path.home() else str(root)
            out.append(Entry(label, str(root), True, 0, 0.0))
        return out

    def resolve(self, raw: str) -> Path:
        path = Path(raw).expanduser()
        if not path.is_absolute():
            raise ValueError("path must be absolute")
        return path.resolve()

    def list(self, raw: str) -> list[Entry]:
        folder = self.resolve(raw)
        if not folder.is_dir():
            raise FileNotFoundError(raw)
        entries = []
        with os.scandir(folder) as it:
            for item in it:
                if item.name.startswith(".") or item.name.lower() in ("desktop.ini", "thumbs.db"):
                    continue
                try:
                    st = item.stat()
                    is_dir = item.is_dir()
                except OSError:
                    continue
                entries.append(
                    Entry(item.name, item.path, is_dir, 0 if is_dir else st.st_size, st.st_mtime)
                )
                if len(entries) >= MAX_LIST_ENTRIES:
                    break
        entries.sort(key=lambda e: (not e.is_dir, e.name.lower()))
        return entries

    def file(self, raw: str) -> Path:
        path = self.resolve(raw)
        if not path.is_file():
            raise FileNotFoundError(raw)
        return path


# --- Mouse and keyboard -----------------------------------------------------------------

BUTTONS = ("left", "right", "middle")
KEYS = {
    "enter": 0x0D,
    "backspace": 0x08,
    "tab": 0x09,
    "escape": 0x1B,
    "space": 0x20,
    "left": 0x25,
    "up": 0x26,
    "right": 0x27,
    "down": 0x28,
    "delete": 0x2E,
    "home": 0x24,
    "end": 0x23,
    "pageup": 0x21,
    "pagedown": 0x22,
    "windows": 0x5B,
    "alt_tab": -1,
    "show_desktop": -2,
    "task_manager": -3,
    "copy": -4,
    "paste": -5,
}


class InputBackend:
    """Windows SendInput through ctypes; [supported] is False elsewhere."""

    MOUSEEVENTF_MOVE = 0x0001
    MOUSEEVENTF_WHEEL = 0x0800
    DOWN_UP = {"left": (0x0002, 0x0004), "right": (0x0008, 0x0010), "middle": (0x0020, 0x0040)}
    KEYEVENTF_KEYUP = 0x0002
    KEYEVENTF_UNICODE = 0x0004
    VK_CONTROL, VK_MENU, VK_SHIFT, VK_LWIN = 0x11, 0x12, 0x10, 0x5B

    def __init__(self) -> None:
        self.supported = sys.platform == "win32"

    def _user32(self):
        import ctypes

        return ctypes.windll.user32  # type: ignore[attr-defined]

    def move(self, dx: int, dy: int) -> None:
        self._user32().mouse_event(self.MOUSEEVENTF_MOVE, dx, dy, 0, 0)

    def click(self, button: str, double: bool) -> None:
        down, up = self.DOWN_UP[button]
        for _ in range(2 if double else 1):
            self._user32().mouse_event(down, 0, 0, 0, 0)
            self._user32().mouse_event(up, 0, 0, 0, 0)

    def scroll(self, amount: int) -> None:
        self._user32().mouse_event(self.MOUSEEVENTF_WHEEL, 0, 0, amount, 0)

    def _vk(self, vk: int, up: bool = False) -> None:
        self._user32().keybd_event(vk, 0, self.KEYEVENTF_KEYUP if up else 0, 0)

    def _chord(self, *vks: int) -> None:
        for vk in vks:
            self._vk(vk)
        for vk in reversed(vks):
            self._vk(vk, up=True)

    def key(self, name: str) -> None:
        vk = KEYS[name]
        if vk == -1:
            self._chord(self.VK_MENU, 0x09)
        elif vk == -2:
            self._chord(self.VK_LWIN, ord("D"))
        elif vk == -3:
            self._chord(self.VK_CONTROL, self.VK_SHIFT, 0x1B)
        elif vk == -4:
            self._chord(self.VK_CONTROL, ord("C"))
        elif vk == -5:
            self._chord(self.VK_CONTROL, ord("V"))
        else:
            self._chord(vk)

    def type_text(self, text: str) -> None:
        import ctypes
        from ctypes import wintypes

        class KEYBDINPUT(ctypes.Structure):
            _fields_ = [
                ("wVk", wintypes.WORD),
                ("wScan", wintypes.WORD),
                ("dwFlags", wintypes.DWORD),
                ("time", wintypes.DWORD),
                ("dwExtraInfo", ctypes.POINTER(ctypes.c_ulong)),
            ]

        class _U(ctypes.Union):
            _fields_ = [("ki", KEYBDINPUT), ("pad", ctypes.c_byte * 32)]

        class INPUT(ctypes.Structure):
            _fields_ = [("type", wintypes.DWORD), ("u", _U)]

        user32 = self._user32()
        for ch in text:
            if ch == "\n":
                self._chord(KEYS["enter"])
                continue
            data = ch.encode("utf-16-le")
            for i in range(0, len(data), 2):
                code = int.from_bytes(data[i : i + 2], "little")
                for flags in (
                    self.KEYEVENTF_UNICODE,
                    self.KEYEVENTF_UNICODE | self.KEYEVENTF_KEYUP,
                ):
                    inp = INPUT(type=1)
                    inp.u.ki = KEYBDINPUT(0, code, flags, 0, None)
                    user32.SendInput(1, ctypes.byref(inp), ctypes.sizeof(INPUT))
            time.sleep(0.002)


class RemoteInput:
    def __init__(self, backend: InputBackend | None = None) -> None:
        self.backend = backend or InputBackend()

    @property
    def available(self) -> bool:
        return bool(self.backend.supported)

    def _check(self) -> None:
        if not self.available:
            raise RemoteUnsupported("mouse and keyboard control only work on Windows")

    def move(self, dx: int, dy: int) -> None:
        self._check()
        self.backend.move(
            max(-MOVE_LIMIT, min(MOVE_LIMIT, dx)), max(-MOVE_LIMIT, min(MOVE_LIMIT, dy))
        )

    def click(self, button: str, double: bool = False) -> None:
        if button not in BUTTONS:
            raise ValueError(button)
        self._check()
        self.backend.click(button, double)

    def scroll(self, amount: int) -> None:
        self._check()
        self.backend.scroll(max(-2400, min(2400, amount)))

    def key(self, name: str) -> None:
        if name not in KEYS:
            raise ValueError(name)
        self._check()
        self.backend.key(name)

    def type_text(self, text: str) -> None:
        self._check()
        self.backend.type_text(text[:MAX_TYPE_CHARS])


# --- Screenshots ------------------------------------------------------------------------


def _grab_jpeg(max_width: int, quality: int) -> bytes:
    from PIL import ImageGrab

    image = ImageGrab.grab(all_screens=True).convert("RGB")
    if image.width > max_width:
        image = image.resize((max_width, round(image.height * max_width / image.width)))
    out = io.BytesIO()
    image.save(out, "JPEG", quality=quality, optimize=True)
    return out.getvalue()


def _grab_available() -> bool:
    if sys.platform not in ("win32", "darwin"):
        return False
    try:
        from PIL import ImageGrab  # noqa: F401
    except Exception:  # noqa: BLE001
        return False
    return True


class Screenshots:
    def __init__(
        self,
        grab: Callable[[int, int], bytes] = _grab_jpeg,
        available: bool | None = None,
    ) -> None:
        self._grab = grab
        self.available = _grab_available() if available is None else available

    def take(self, max_width: int = SCREENSHOT_MAX_WIDTH, quality: int = 70) -> bytes:
        if not self.available:
            raise RemoteUnsupported("screenshots need Windows (or macOS) with Pillow")
        return self._grab(max(320, min(max_width, 3840)), max(30, min(quality, 95)))
