"""Runs Claude Code (`claude -p`) on this PC for the phone.

Claude Code must be installed and logged in on the PC (run `claude` once in a terminal).
The task is written to the process's stdin, never put on a command line or in a shell, so
no quoting or injection issue exists. Output is kept as raw lines (stream-json, one JSON object
per line, or plain text); the phone parses them.
"""

import contextlib
import os
import re
import shutil
import subprocess  # noqa: S404
import threading
import time
import uuid
from collections.abc import Callable, Sequence
from dataclasses import dataclass, field
from typing import Any

from .codefolders import CodeFolders, FolderNotAllowed

MAX_TASK_CHARS = 20_000
MAX_LINES = 5000
MAX_RUNNING = 4
MAX_SESSIONS = 50
MODEL_PATTERN = re.compile(r"^[A-Za-z0-9][A-Za-z0-9._\-\[\]]{0,63}$")
PERMISSION_MODES = ("default", "acceptEdits", "plan")
# The session link `claude remote-control` prints, opened on the phone in the Claude app.
REMOTE_URL = re.compile(r"https://claude\.ai/\S+")


class CodeError(Exception):
    def __init__(self, status: int, message: str) -> None:
        super().__init__(message)
        self.status = status
        self.message = message


def find_claude() -> str | None:
    return os.environ.get("ULTILAUNCHER_CLAUDE") or shutil.which("claude")


def build_remote_command(claude: str) -> list[str]:
    """`claude remote-control`: a Claude Code session you drive from the Claude app or claude.ai."""
    return [claude, "remote-control"]


def build_command(claude: str, model: str | None, permission_mode: str) -> list[str]:
    """Argument list for `claude -p` (the prompt itself comes on stdin)."""
    cmd = [claude, "-p", "--output-format", "stream-json", "--verbose"]
    cmd += ["--permission-mode", permission_mode]
    if model:
        cmd += ["--model", model]
    return cmd


@dataclass
class CodeSession:
    id: str
    task: str
    folder: str
    model: str | None
    started: float
    status: str = "running"  # running | done | failed | stopped
    exit_code: int | None = None
    kind: str = "task"  # task | remote
    url: str | None = None
    lines: list[tuple[str, str]] = field(default_factory=list)  # (stream, text)
    dropped: int = 0  # lines discarded from the front
    proc: Any = None
    cond: threading.Condition = field(default_factory=threading.Condition)

    def summary(self) -> dict[str, Any]:
        return {
            "id": self.id,
            "task": self.task[:200],
            "folder": self.folder,
            "model": self.model,
            "status": self.status,
            "started": self.started,
            "exit_code": self.exit_code,
            "kind": self.kind,
            "url": self.url,
        }


Spawner = Callable[[Sequence[str], str], Any]


def _spawn(args: Sequence[str], cwd: str) -> Any:
    return subprocess.Popen(  # noqa: S603
        list(args),
        cwd=cwd,
        stdin=subprocess.PIPE,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
        encoding="utf-8",
        errors="replace",
        bufsize=1,
        creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
    )


class CodeRunner:
    def __init__(
        self,
        folders: CodeFolders,
        spawner: Spawner = _spawn,
        locate: Callable[[], str | None] = find_claude,
        clock: Callable[[], float] = time.time,
    ) -> None:
        self.folders = folders
        self._spawn = spawner
        self._locate = locate
        self._clock = clock
        self._sessions: dict[str, CodeSession] = {}
        self._lock = threading.Lock()

    @property
    def available(self) -> bool:
        return self._locate() is not None

    def start(
        self,
        task: str,
        folder: str,
        model: str | None = None,
        permission_mode: str = "acceptEdits",
    ) -> CodeSession:
        task = task.strip()
        if not task or len(task) > MAX_TASK_CHARS:
            raise CodeError(400, "Task is empty or too long")
        if model is not None and not MODEL_PATTERN.match(model):
            raise CodeError(400, "Invalid model name")
        if permission_mode not in PERMISSION_MODES:
            raise CodeError(400, "Invalid permission mode")
        try:
            cwd = self.folders.resolve_allowed(folder)
        except FolderNotAllowed as exc:
            raise CodeError(403, str(exc)) from exc
        claude = self._locate()
        if claude is None:
            raise CodeError(
                501, "Claude Code is not installed on the PC (install it and log in with `claude`)"
            )
        with self._lock:
            if sum(1 for s in self._sessions.values() if s.status == "running") >= MAX_RUNNING:
                raise CodeError(429, "Too many Claude Code sessions are running")
            session = CodeSession(uuid.uuid4().hex[:12], task, str(cwd), model, self._clock())
            try:
                session.proc = self._spawn(build_command(claude, model, permission_mode), str(cwd))
            except OSError as exc:
                raise CodeError(500, f"Could not start Claude Code: {exc.strerror or exc}") from exc
            self._sessions[session.id] = session
            self._trim()
        threading.Thread(target=self._pump, args=(session, task), daemon=True).start()
        return session

    def start_remote(self, folder: str) -> CodeSession:
        """Starts `claude remote-control` in [folder]; its link appears as [CodeSession.url]."""
        try:
            cwd = self.folders.resolve_allowed(folder)
        except FolderNotAllowed as exc:
            raise CodeError(403, str(exc)) from exc
        claude = self._locate()
        if claude is None:
            raise CodeError(
                501, "Claude Code is not installed on the PC (install it and log in with `claude`)"
            )
        with self._lock:
            if sum(1 for s in self._sessions.values() if s.status == "running") >= MAX_RUNNING:
                raise CodeError(429, "Too many Claude Code sessions are running")
            session = CodeSession(
                uuid.uuid4().hex[:12],
                "Remote control",
                str(cwd),
                None,
                self._clock(),
                kind="remote",
            )
            try:
                session.proc = self._spawn(build_remote_command(claude), str(cwd))
            except OSError as exc:
                raise CodeError(500, f"Could not start Claude Code: {exc.strerror or exc}") from exc
            self._sessions[session.id] = session
            self._trim()
        threading.Thread(target=self._pump, args=(session, None), daemon=True).start()
        return session

    def _trim(self) -> None:
        if len(self._sessions) <= MAX_SESSIONS:
            return
        done = sorted(
            (s for s in self._sessions.values() if s.status != "running"), key=lambda s: s.started
        )
        for old in done[: len(self._sessions) - MAX_SESSIONS]:
            del self._sessions[old.id]

    def _append(self, session: CodeSession, stream: str, text: str) -> None:
        with session.cond:
            if session.url is None and (match := REMOTE_URL.search(text)):
                session.url = match.group(0).rstrip(").,'\"")
            session.lines.append((stream, text))
            if len(session.lines) > MAX_LINES:
                del session.lines[0]
                session.dropped += 1
            session.cond.notify_all()

    def _pump(self, session: CodeSession, task: str | None) -> None:
        proc = session.proc
        try:
            with contextlib.suppress(OSError):
                if task is not None:
                    proc.stdin.write(task)
                proc.stdin.close()
            for line in proc.stdout:
                self._append(session, "out", line.rstrip("\r\n"))
            code = proc.wait()
        except Exception as exc:  # noqa: BLE001
            self._append(session, "err", f"companion error: {exc}")
            code = -1
        with session.cond:
            session.exit_code = code
            if session.status == "running":
                session.status = "done" if code == 0 else "failed"
            session.cond.notify_all()

    def list(self) -> list[dict[str, Any]]:
        with self._lock:
            sessions = sorted(self._sessions.values(), key=lambda s: s.started, reverse=True)
        return [s.summary() for s in sessions]

    def get(self, session_id: str) -> CodeSession | None:
        with self._lock:
            return self._sessions.get(session_id)

    def events(self, session: CodeSession, after: int, wait: float) -> dict[str, Any]:
        """Lines are numbered from 1. Returns those above [after], waiting up to [wait] seconds."""
        deadline = time.monotonic() + wait
        with session.cond:
            while (
                after >= session.dropped + len(session.lines)
                and session.status == "running"
                and (remaining := deadline - time.monotonic()) > 0
            ):
                session.cond.wait(remaining)
            first = max(after, session.dropped)
            items = [
                {"n": first + i + 1, "stream": stream, "text": text}
                for i, (stream, text) in enumerate(session.lines[first - session.dropped :])
            ]
            return {
                "events": items,
                "next": session.dropped + len(session.lines),
                "status": session.status,
                "exit_code": session.exit_code,
            }

    def stop(self, session: CodeSession) -> bool:
        with session.cond:
            if session.status != "running":
                return False
            session.status = "stopped"
        with contextlib.suppress(OSError):
            session.proc.terminate()
        return True

    def stop_all(self) -> None:
        for s in list(self._sessions.values()):
            self.stop(s)
