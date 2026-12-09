"""HTTP API served to the phone (HTTPS on the LAN; see server.py).

Protocol summary (v1). Everything except /api/health and POST /api/pair needs
`Authorization: Bearer <token>`.

    GET    /api/health                 liveness, no auth
    POST   /api/pair                   {key, device_name} -> {token, name, ...}
    GET    /api/version               {version, protocol, capabilities[]}
    GET    /api/status                CPU/RAM/drives/GPU/uptime
    GET    /api/clipboard             {text}
    POST   /api/clipboard             {text}
    POST   /api/files                 multipart, field "file" (repeatable): phone -> PC
    GET    /api/files                 files the PC queued for the phone
    GET    /api/files/{id}            download a queued file
    DELETE /api/files/{id}            phone confirms it saved the file
    POST   /api/power/{action}        lock|sleep|restart|shutdown, body {"confirm": true}

Phase 7 additions (each is listed in /api/version "capabilities" only when usable on this PC):
    claude-code:
    GET    /api/code/folders          {folders: [{path, name}]} allowed repo roots
    POST   /api/code/sessions         {task, folder, model?, permission_mode?} -> session
    GET    /api/code/sessions         {sessions: [{id, task, folder, status, started, exit_code}]}
    GET    /api/code/sessions/{id}/events?after=N&wait=S
                                      {events: [{n, stream, text}], next, status, exit_code}
    POST   /api/code/sessions/{id}/stop
    notifications:
    POST   /api/notifications         {app, title, text, key} -> {result: shown|duplicate|...}
    media:
    POST   /api/media/{playpause|next|previous|volume_up|volume_down|mute}
    POST   /api/media/volume          {level: 0-100}   (needs pycaw)
    open-url:
    POST   /api/open                  {url}            http/https only
    scrcpy:
    POST   /api/mirror/start          {phone_ip, port?}
    GET    /api/mirror/status         POST /api/mirror/stop
"""

import platform
from dataclasses import dataclass, field
from pathlib import Path
from typing import Annotated, Any

from fastapi import Depends, FastAPI, File, Header, HTTPException, Query, Request, UploadFile
from fastapi.responses import FileResponse, JSONResponse
from pydantic import BaseModel, Field

from . import __version__
from .claude_code import CodeError, CodeRunner
from .clipboard import (
    MAX_CLIPBOARD_CHARS,
    ClipboardBackend,
    ClipboardUnavailable,
    PyperclipBackend,
)
from .codefolders import CodeFolders
from .files import (
    MAX_UPLOAD_BYTES,
    Outbox,
    TooLarge,
    sanitize_filename,
    save_stream,
    unique_path,
)
from .media import ACTIONS as MEDIA_ACTIONS
from .media import MediaController, MediaUnsupported
from .mirror import MirrorController, MirrorError
from .notify import Notifier
from .openurl import UrlOpener, validate_url
from .pairing import Device, PairingManager, RateLimited
from .power import COMMANDS, PowerController, PowerUnsupported
from .sysinfo import collect_status

PROTOCOL = 1
BASE_CAPABILITIES = ["status", "clipboard", "files", "power"]


@dataclass
class AppState:
    pairing: PairingManager
    inbox: Path
    outbox: Outbox = field(default_factory=Outbox)
    clipboard: ClipboardBackend = field(default_factory=PyperclipBackend)
    power: PowerController = field(default_factory=PowerController)
    status_fn: Any = collect_status
    max_upload_bytes: int = MAX_UPLOAD_BYTES
    code: CodeRunner | None = None
    notifier: Notifier = field(default_factory=Notifier)
    media: MediaController = field(default_factory=MediaController)
    opener: UrlOpener = field(default_factory=UrlOpener)
    mirror: MirrorController = field(default_factory=MirrorController)

    def capabilities(self) -> list[str]:
        caps = list(BASE_CAPABILITIES)
        if self.code is not None and self.code.available:
            caps.append("claude-code")
        if self.notifier.available:
            caps.append("notifications")
        if self.media.supported:
            caps.append("media")
        caps.append("open-url")
        if self.mirror.available:
            caps.append("scrcpy")
        return caps


class PairRequest(BaseModel):
    key: str = Field(max_length=200)
    device_name: str = Field(default="Phone", max_length=100)


class ClipboardBody(BaseModel):
    text: str = Field(max_length=MAX_CLIPBOARD_CHARS)


class PowerBody(BaseModel):
    confirm: bool = False


class CodeSessionBody(BaseModel):
    task: str = Field(max_length=20_000)
    folder: str = Field(max_length=1000)
    model: str | None = Field(default=None, max_length=64)
    permission_mode: str = Field(default="acceptEdits", max_length=20)


class NotificationBody(BaseModel):
    app: str = Field(default="", max_length=100)
    title: str = Field(default="", max_length=200)
    text: str = Field(default="", max_length=1000)
    key: str = Field(max_length=300)


class VolumeBody(BaseModel):
    level: int = Field(ge=0, le=100)


class OpenBody(BaseModel):
    url: str = Field(max_length=4096)


class MirrorBody(BaseModel):
    phone_ip: str = Field(max_length=64)
    port: int | None = Field(default=None, ge=1, le=65535)


def create_app(state: AppState | None = None) -> FastAPI:
    if state is None:
        from .paths import data_dir, downloads_dir

        state = AppState(PairingManager(data_dir() / "devices.json"), downloads_dir())
        state.code = CodeRunner(CodeFolders(data_dir() / "code_folders.json"))
    app = FastAPI(title="UltiLauncher Companion", version=__version__)
    app.state.companion = state

    def require_device(authorization: Annotated[str | None, Header()] = None) -> Device:
        scheme, _, token = (authorization or "").partition(" ")
        device = state.pairing.verify(token.strip()) if scheme.lower() == "bearer" else None
        if device is None:
            raise HTTPException(
                401, "Missing or invalid token", headers={"WWW-Authenticate": "Bearer"}
            )
        return device

    Auth = Annotated[Device, Depends(require_device)]  # noqa: N806

    @app.get("/api/health")
    def health() -> dict[str, str]:
        return {"status": "ok", "version": __version__, "host": platform.node()}

    @app.post("/api/pair")
    def pair(body: PairRequest, request: Request) -> JSONResponse:
        client = request.client.host if request.client else "?"
        try:
            token = state.pairing.redeem(body.key, body.device_name, client)
        except RateLimited as exc:
            raise HTTPException(
                429, "Too many attempts", headers={"Retry-After": str(exc.retry_after)}
            ) from exc
        if token is None:
            raise HTTPException(403, "Pairing key is wrong, expired or already used")
        return JSONResponse(
            {
                "token": token,
                "name": platform.node(),
                "version": __version__,
                "protocol": PROTOCOL,
                "capabilities": state.capabilities(),
            }
        )

    @app.get("/api/version")
    def version(_: Auth) -> dict[str, Any]:
        return {"version": __version__, "protocol": PROTOCOL, "capabilities": state.capabilities()}

    @app.get("/api/status")
    def status(_: Auth) -> dict[str, Any]:
        return state.status_fn()

    @app.get("/api/clipboard")
    def get_clipboard(_: Auth) -> dict[str, str]:
        try:
            return {"text": state.clipboard.get()}
        except ClipboardUnavailable as exc:
            raise HTTPException(503, "Clipboard unavailable on this PC") from exc

    @app.post("/api/clipboard")
    def set_clipboard(body: ClipboardBody, _: Auth) -> dict[str, int]:
        try:
            state.clipboard.set(body.text)
        except ClipboardUnavailable as exc:
            raise HTTPException(503, "Clipboard unavailable on this PC") from exc
        return {"length": len(body.text)}

    @app.post("/api/files")
    def upload(
        files: Annotated[list[UploadFile], File(alias="file")], request: Request, _: Auth
    ) -> dict[str, Any]:
        declared = int(request.headers.get("content-length") or 0)
        if declared > state.max_upload_bytes + 1024 * 1024:
            raise HTTPException(413, "File too large")
        saved = []
        for part in files:
            target = unique_path(state.inbox, sanitize_filename(part.filename))
            try:
                size = save_stream(part.file, target, state.max_upload_bytes)
            except TooLarge as exc:
                raise HTTPException(413, "File too large") from exc
            saved.append({"name": target.name, "size": size})
        return {"saved": saved}

    @app.get("/api/files")
    def list_files(_: Auth) -> dict[str, Any]:
        return {
            "files": [{"id": f.id, "name": f.name, "size": f.size} for f in state.outbox.list()]
        }

    @app.get("/api/files/{file_id}")
    def download(file_id: str, _: Auth) -> FileResponse:
        item = state.outbox.get(file_id)
        if item is None:
            raise HTTPException(404, "No such file")
        return FileResponse(item.path, filename=item.name, media_type="application/octet-stream")

    @app.delete("/api/files/{file_id}")
    def forget(file_id: str, _: Auth) -> dict[str, bool]:
        return {"removed": state.outbox.remove(file_id)}

    @app.post("/api/power/{action}")
    def power(action: str, _: Auth, body: PowerBody | None = None) -> dict[str, str]:
        if action not in COMMANDS:
            raise HTTPException(404, "Unknown power action")
        if body is None or body.confirm is not True:
            raise HTTPException(400, 'Send {"confirm": true} to confirm')
        try:
            state.power.execute(action)
        except PowerUnsupported as exc:
            raise HTTPException(501, str(exc)) from exc
        return {"status": "ok", "action": action}

    # --- Claude Code -------------------------------------------------------------------

    def code_runner() -> CodeRunner:
        if state.code is None:
            raise HTTPException(501, "Claude Code runner is not configured")
        return state.code

    @app.get("/api/code/folders")
    def code_folders(_: Auth) -> dict[str, Any]:
        folders = code_runner().folders.list()
        return {"folders": [{"path": f, "name": Path(f).name or f} for f in folders]}

    @app.post("/api/code/sessions")
    def code_start(body: CodeSessionBody, _: Auth) -> dict[str, Any]:
        try:
            session = code_runner().start(body.task, body.folder, body.model, body.permission_mode)
        except CodeError as exc:
            raise HTTPException(exc.status, exc.message) from exc
        return session.summary()

    @app.get("/api/code/sessions")
    def code_list(_: Auth) -> dict[str, Any]:
        return {"sessions": code_runner().list()}

    @app.get("/api/code/sessions/{session_id}/events")
    def code_events(
        session_id: str, _: Auth, after: int = Query(0, ge=0), wait: float = Query(0, ge=0, le=30)
    ) -> dict[str, Any]:
        runner = code_runner()
        session = runner.get(session_id)
        if session is None:
            raise HTTPException(404, "No such session")
        return runner.events(session, after, wait)

    @app.post("/api/code/sessions/{session_id}/stop")
    def code_stop(session_id: str, _: Auth) -> dict[str, Any]:
        runner = code_runner()
        session = runner.get(session_id)
        if session is None:
            raise HTTPException(404, "No such session")
        return {"stopped": runner.stop(session), **session.summary()}

    # --- Notifications -----------------------------------------------------------------

    @app.post("/api/notifications")
    def notify(body: NotificationBody, _: Auth) -> dict[str, str]:
        if not state.notifier.available:
            raise HTTPException(501, "Toast notifications are not available on this PC")
        result = state.notifier.post(body.app, body.title, body.text, body.key)
        if result == "rate_limited":
            raise HTTPException(429, "Too many notifications", headers={"Retry-After": "10"})
        return {"result": result}

    # --- Media -------------------------------------------------------------------------

    @app.post("/api/media/volume")
    def media_volume(body: VolumeBody, _: Auth) -> dict[str, int]:
        try:
            state.media.volume(body.level)
        except MediaUnsupported as exc:
            raise HTTPException(501, str(exc)) from exc
        return {"level": body.level}

    @app.post("/api/media/{action}")
    def media_key(action: str, _: Auth) -> dict[str, str]:
        if action not in MEDIA_ACTIONS:
            raise HTTPException(404, "Unknown media action")
        try:
            state.media.press(action)
        except MediaUnsupported as exc:
            raise HTTPException(501, str(exc)) from exc
        return {"status": "ok", "action": action}

    # --- Open on PC --------------------------------------------------------------------

    @app.post("/api/open")
    def open_url(body: OpenBody, _: Auth) -> dict[str, str]:
        url = validate_url(body.url)
        if url is None:
            raise HTTPException(400, "Only http and https links can be opened")
        if not state.opener.open(url):
            raise HTTPException(502, "The PC could not open a browser")
        return {"status": "ok"}

    # --- Mirror (scrcpy) ---------------------------------------------------------------

    @app.post("/api/mirror/start")
    def mirror_start(body: MirrorBody, _: Auth) -> dict[str, Any]:
        try:
            return state.mirror.start(body.phone_ip, body.port)
        except MirrorError as exc:
            raise HTTPException(exc.status, exc.message) from exc

    @app.get("/api/mirror/status")
    def mirror_status(_: Auth) -> dict[str, Any]:
        return state.mirror.status()

    @app.post("/api/mirror/stop")
    def mirror_stop(_: Auth) -> dict[str, bool]:
        return {"stopped": state.mirror.stop()}

    return app
