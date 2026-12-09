"""Phone notifications shown as Windows toasts, with rate limiting and de-duplication by key."""

import logging
import sys
import time
from collections import deque
from collections.abc import Callable
from typing import Protocol

log = logging.getLogger(__name__)

DEDUPE_SECONDS = 60.0
RATE_WINDOW_SECONDS = 10.0
RATE_MAX = 8


class ToastBackend(Protocol):
    available: bool

    def show(self, app: str, title: str, text: str) -> None: ...


class WindowsToastBackend:
    """Uses the `windows-toasts` package (Windows 10/11 only); no-op elsewhere."""

    def __init__(self) -> None:
        self._toaster = None
        self.available = False
        if sys.platform != "win32":
            return
        try:
            from windows_toasts import WindowsToaster

            self._toaster = WindowsToaster("UltiLauncher")
            self.available = True
        except Exception:  # noqa: BLE001  (missing or broken optional dependency)
            log.warning("windows-toasts is not available; notifications will not be shown")

    def show(self, app: str, title: str, text: str) -> None:
        if self._toaster is None:
            log.info("toast (no backend): %s | %s | %s", app, title, text)
            return
        from windows_toasts import Toast

        toast = Toast()
        toast.text_fields = [f"{app}: {title}" if app and title else (title or app), text]
        self._toaster.show_toast(toast)


class Notifier:
    def __init__(
        self,
        backend: ToastBackend | None = None,
        clock: Callable[[], float] = time.monotonic,
    ) -> None:
        self.backend = backend or WindowsToastBackend()
        self._clock = clock
        self._seen: dict[str, float] = {}
        self._recent: deque[float] = deque()

    @property
    def available(self) -> bool:
        return self.backend.available

    def post(self, app: str, title: str, text: str, key: str) -> str:
        """Returns "shown", "duplicate" or "rate_limited"."""
        now = self._clock()
        self._seen = {k: t for k, t in self._seen.items() if now - t < DEDUPE_SECONDS}
        if key in self._seen:
            return "duplicate"
        while self._recent and now - self._recent[0] > RATE_WINDOW_SECONDS:
            self._recent.popleft()
        if len(self._recent) >= RATE_MAX:
            return "rate_limited"
        self._seen[key] = now
        self._recent.append(now)
        self.backend.show(app, title, text)
        return "shown"
