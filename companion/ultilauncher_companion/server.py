"""Ties the pieces together: certificate, state, the HTTPS server and the pairing URI."""

import os
import platform
import threading
import time
from pathlib import Path

import psutil
import uvicorn

from .app import AppState, create_app
from .claude_code import CodeRunner
from .codefolders import CodeFolders
from .netinfo import advertised_ip, mac_for
from .pairing import PairingManager, pairing_uri
from .paths import data_dir, downloads_dir
from .tls import ensure_certificate, fingerprint

DEFAULT_PORT = 8765


class Companion:
    def __init__(
        self,
        host: str = "0.0.0.0",  # noqa: S104  (LAN only; the phone must reach us)
        port: int = DEFAULT_PORT,
        directory: Path | None = None,
        advertise: str | None = None,
    ):
        # Address put in the pairing QR: "lan" (default), "tailscale", or a literal IPv4.
        self.advertise = advertise or os.environ.get("ULTILAUNCHER_ADVERTISE", "lan")
        self.host = host
        self.port = port
        self.directory = directory or data_dir()
        self.cert_path, self.key_path = ensure_certificate(self.directory)
        self.fingerprint = fingerprint(self.cert_path)
        self.state = AppState(PairingManager(self.directory / "devices.json"), downloads_dir())
        self.code_folders = CodeFolders(self.directory / "code_folders.json")
        self.state.code = CodeRunner(self.code_folders)
        self.app = create_app(self.state)
        self._server: uvicorn.Server | None = None
        self._thread: threading.Thread | None = None

    def _config(self) -> uvicorn.Config:
        return uvicorn.Config(
            self.app,
            host=self.host,
            port=self.port,
            ssl_certfile=str(self.cert_path),
            ssl_keyfile=str(self.key_path),
            log_level="info",
        )

    def new_pairing_uri(self) -> str:
        """Create a fresh one-time key (invalidating any earlier one) and the URI for the QR."""
        ip = advertised_ip(self.advertise)
        key = self.state.pairing.new_key()
        return pairing_uri(ip, self.port, key, self.fingerprint, platform.node(), mac_for(ip))

    def run(self) -> None:
        """Serve in the calling thread (headless mode)."""
        psutil.cpu_percent(interval=None)  # prime, so the first status isn't 0
        uvicorn.Server(self._config()).run()

    def start(self) -> None:
        """Serve in a background thread (tray mode)."""
        psutil.cpu_percent(interval=None)
        self._server = uvicorn.Server(self._config())
        self._thread = threading.Thread(
            target=self._server.run, name="companion-server", daemon=True
        )
        self._thread.start()
        deadline = time.monotonic() + 10
        while not self._server.started and self._thread.is_alive() and time.monotonic() < deadline:
            time.sleep(0.05)

    def stop(self) -> None:
        if self.state.code:
            self.state.code.stop_all()
        self.state.mirror.stop()
        if self._server:
            self._server.should_exit = True
        if self._thread:
            self._thread.join(timeout=5)
