"""Clipboard access behind a small interface, so tests can use a fake."""

from typing import Protocol

MAX_CLIPBOARD_CHARS = 1_000_000


class ClipboardUnavailable(Exception):
    pass


class ClipboardBackend(Protocol):
    def get(self) -> str: ...

    def set(self, text: str) -> None: ...


class PyperclipBackend:
    """Clipboard through pyperclip (works out of the box on Windows)."""

    def get(self) -> str:
        import pyperclip

        try:
            return pyperclip.paste()
        except pyperclip.PyperclipException as exc:
            raise ClipboardUnavailable(str(exc)) from exc

    def set(self, text: str) -> None:
        import pyperclip

        try:
            pyperclip.copy(text)
        except pyperclip.PyperclipException as exc:
            raise ClipboardUnavailable(str(exc)) from exc
