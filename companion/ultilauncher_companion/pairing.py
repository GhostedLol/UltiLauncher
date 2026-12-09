"""Pairing: a one-time key shown as a QR code, exchanged once for a long bearer token.

Only a SHA-256 hash of each token is stored on the PC. The token itself is 256 random
bits, so a plain hash is enough (no password stretching needed).
"""

import hashlib
import hmac
import json
import secrets
import threading
import time
import uuid
from collections import deque
from collections.abc import Callable
from dataclasses import asdict, dataclass
from pathlib import Path
from urllib.parse import urlencode

KEY_TTL_SECONDS = 300
RATE_LIMIT_ATTEMPTS = 5
RATE_LIMIT_WINDOW = 60.0


def hash_token(token: str) -> str:
    return hashlib.sha256(token.encode()).hexdigest()


def pairing_uri(host: str, port: int, key: str, fingerprint: str, name: str, mac: str) -> str:
    query = urlencode({"h": host, "p": port, "k": key, "fp": fingerprint, "n": name, "m": mac})
    return f"ultilauncher-pair://?{query}"


@dataclass
class Device:
    id: str
    name: str
    token_hash: str
    created: float


class RateLimited(Exception):
    def __init__(self, retry_after: int) -> None:
        super().__init__("too many pairing attempts")
        self.retry_after = retry_after


class PairingManager:
    def __init__(
        self,
        store: Path | None = None,
        clock: Callable[[], float] = time.time,
    ) -> None:
        self._store = store
        self._clock = clock
        self._lock = threading.Lock()
        self._key: str | None = None
        self._key_expires = 0.0
        self._attempts: dict[str, deque[float]] = {}
        self._devices: list[Device] = self._load()
        self.on_change: list[Callable[[], None]] = []

    # persistence

    def _load(self) -> list[Device]:
        if not self._store or not self._store.exists():
            return []
        try:
            return [Device(**d) for d in json.loads(self._store.read_text())]
        except (OSError, ValueError, TypeError):
            return []

    def _save(self) -> None:
        if not self._store:
            return
        tmp = self._store.with_suffix(".tmp")
        tmp.write_text(json.dumps([asdict(d) for d in self._devices]))
        try:
            tmp.chmod(0o600)
        except OSError:
            pass
        tmp.replace(self._store)

    def _notify(self) -> None:
        for callback in list(self.on_change):
            callback()

    # one-time key

    def new_key(self) -> str:
        """Create (and replace) the single active one-time key."""
        with self._lock:
            self._key = secrets.token_urlsafe(18)
            self._key_expires = self._clock() + KEY_TTL_SECONDS
            return self._key

    def cancel_key(self) -> None:
        with self._lock:
            self._key = None

    def key_valid_seconds(self) -> int:
        with self._lock:
            if not self._key:
                return 0
            return max(0, int(self._key_expires - self._clock()))

    def _check_rate(self, client: str) -> None:
        now = self._clock()
        window = self._attempts.setdefault(client, deque())
        while window and now - window[0] > RATE_LIMIT_WINDOW:
            window.popleft()
        if len(window) >= RATE_LIMIT_ATTEMPTS:
            raise RateLimited(max(1, int(RATE_LIMIT_WINDOW - (now - window[0]))))
        window.append(now)

    def redeem(self, key: str, device_name: str, client: str = "?") -> str | None:
        """Exchange the one-time key for a bearer token. None if wrong, expired or used."""
        with self._lock:
            self._check_rate(client)
            active = self._key
            valid = active is not None and self._clock() <= self._key_expires
            # Always compare, so timing doesn't reveal whether a key is active.
            match = hmac.compare_digest(key.encode(), (active or "").encode())
            if not (valid and match):
                return None
            self._key = None  # single use
            token = secrets.token_urlsafe(32)
            name = (device_name or "Phone").strip()[:60] or "Phone"
            device = Device(uuid.uuid4().hex[:8], name, hash_token(token), self._clock())
            self._devices.append(device)
            self._save()
        self._notify()
        return token

    # tokens

    def verify(self, token: str) -> Device | None:
        digest = hash_token(token)
        found = None
        with self._lock:
            for device in self._devices:
                if hmac.compare_digest(device.token_hash, digest):
                    found = device
        return found

    def devices(self) -> list[Device]:
        with self._lock:
            return list(self._devices)

    def revoke(self, device_id: str) -> bool:
        with self._lock:
            before = len(self._devices)
            self._devices = [d for d in self._devices if d.id != device_id]
            changed = len(self._devices) != before
            if changed:
                self._save()
        if changed:
            self._notify()
        return changed

    def revoke_all(self) -> None:
        with self._lock:
            self._devices = []
            self._save()
        self._notify()
