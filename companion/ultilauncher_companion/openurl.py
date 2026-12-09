"""Open a link from the phone in the PC's default browser. Only http and https."""

import webbrowser
from collections.abc import Callable
from urllib.parse import urlsplit

MAX_URL_CHARS = 4096


def validate_url(url: str) -> str | None:
    """The cleaned URL, or None if it is not a plain http(s) link."""
    url = url.strip()
    if not url or len(url) > MAX_URL_CHARS:
        return None
    if any(ch.isspace() or ord(ch) < 32 or ord(ch) == 127 for ch in url):
        return None
    try:
        parts = urlsplit(url)
        host = parts.hostname
    except ValueError:
        return None
    if parts.scheme.lower() not in ("http", "https") or not host:
        return None
    return url


class UrlOpener:
    def __init__(self, opener: Callable[[str], object] | None = None) -> None:
        self._opener = opener or (lambda url: webbrowser.open(url, new=2))

    def open(self, url: str) -> bool:
        return bool(self._opener(url))
