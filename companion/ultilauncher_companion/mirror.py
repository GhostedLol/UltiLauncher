"""Mirror the phone on the PC with scrcpy over wireless ADB.

Needs scrcpy (which ships adb) on PATH, or set ULTILAUNCHER_SCRCPY / ULTILAUNCHER_ADB. The phone
must have Wireless debugging on (Android 11+) and have been paired once with `adb pair`.
"""

import ipaddress
import os
import re
import shutil
import subprocess  # noqa: S404
from collections.abc import Callable, Sequence
from pathlib import Path
from typing import Any

DEFAULT_PORT = 5555
NO_WINDOW = getattr(subprocess, "CREATE_NO_WINDOW", 0)


class MirrorError(Exception):
    def __init__(self, status: int, message: str) -> None:
        super().__init__(message)
        self.status = status
        self.message = message


def find_scrcpy() -> str | None:
    return os.environ.get("ULTILAUNCHER_SCRCPY") or shutil.which("scrcpy")


def find_adb(scrcpy: str | None = None) -> str | None:
    configured = os.environ.get("ULTILAUNCHER_ADB") or shutil.which("adb")
    if configured:
        return configured
    if scrcpy:  # the scrcpy Windows zip ships adb next to scrcpy.exe
        for name in ("adb.exe", "adb"):
            candidate = Path(scrcpy).with_name(name)
            if candidate.exists():
                return str(candidate)
    return None


def parse_mdns_port(output: str, ip: str) -> int | None:
    """Wireless-debugging port for [ip] from `adb mdns services` output."""
    for line in output.splitlines():
        match = re.search(r"_adb-tls-connect\._tcp\.?\s+(\S+):(\d+)", line)
        if match and match.group(1) == ip:
            return int(match.group(2))
    return None


def _run(args: Sequence[str], timeout: float) -> tuple[int, str]:
    try:
        done = subprocess.run(  # noqa: S603
            list(args),
            capture_output=True,
            text=True,
            timeout=timeout,
            check=False,
            creationflags=NO_WINDOW,
        )
    except subprocess.TimeoutExpired:
        return 124, "timed out"
    return done.returncode, (done.stdout + done.stderr).strip()


def _popen(args: Sequence[str]) -> Any:
    return subprocess.Popen(  # noqa: S603
        list(args),
        stdin=subprocess.DEVNULL,
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL,
        creationflags=NO_WINDOW,
    )


class MirrorController:
    def __init__(
        self,
        runner: Callable[[Sequence[str], float], tuple[int, str]] = _run,
        popen: Callable[[Sequence[str]], Any] = _popen,
        locate_scrcpy: Callable[[], str | None] = find_scrcpy,
        locate_adb: Callable[[str | None], str | None] = find_adb,
    ) -> None:
        self._run = runner
        self._popen = popen
        self._locate_scrcpy = locate_scrcpy
        self._locate_adb = locate_adb
        self._proc: Any = None
        self._target: str | None = None

    @property
    def available(self) -> bool:
        return self._locate_scrcpy() is not None

    def start(self, phone_ip: str, port: int | None = None) -> dict[str, Any]:
        try:
            ip = ipaddress.ip_address(phone_ip.strip())
        except ValueError as exc:
            raise MirrorError(400, "phone_ip is not an IP address") from exc
        if ip.version != 4 or not (ip.is_private or ip.is_link_local) or ip.is_loopback:
            raise MirrorError(400, "phone_ip must be a local network address")
        if port is not None and not 1 <= port <= 65535:
            raise MirrorError(400, "Invalid port")
        scrcpy = self._locate_scrcpy()
        if scrcpy is None:
            raise MirrorError(501, "scrcpy was not found on the PC (install it and add it to PATH)")
        adb = self._locate_adb(scrcpy)
        if adb is None:
            raise MirrorError(501, "adb was not found on the PC (it ships with scrcpy)")
        if self.status()["running"]:
            raise MirrorError(409, "Already mirroring a phone")
        host = str(ip)
        if port is None:
            code, out = self._run([adb, "mdns", "services"], 10)
            port = (parse_mdns_port(out, host) if code == 0 else None) or DEFAULT_PORT
        target = f"{host}:{port}"
        code, out = self._run([adb, "connect", target], 15)
        if code != 0 or "connected" not in out.lower() or "unable" in out.lower():
            raise MirrorError(
                502,
                f"adb could not connect to {target}: {out or 'no output'}. Turn on Wireless "
                "debugging on the phone and pair it once with `adb pair`.",
            )
        self._proc = self._popen([scrcpy, "--serial", target])
        self._target = target
        return self.status()

    def status(self) -> dict[str, Any]:
        running = self._proc is not None and self._proc.poll() is None
        if not running:
            self._proc = None
        return {
            "running": running,
            "target": self._target if running else None,
            "scrcpy_available": self.available,
        }

    def stop(self) -> bool:
        if self._proc is None or self._proc.poll() is not None:
            self._proc = None
            return False
        self._proc.terminate()
        self._proc = None
        return True
