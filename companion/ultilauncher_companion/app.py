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
    POST   /api/code/remote           {folder} -> session; `claude remote-control`, link in .url
    GET    /api/code/sessions/{id}    session summary (with url once printed)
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

Remote additions:
    notes:
    POST   /api/notes                 {text, title?, open?} -> {name}  saved under Documents
    apps:
    GET    /api/apps                  {apps: [{id, name}]}  Start-menu shortcuts
    POST   /api/apps/launch           {id}
    browse:
    GET    /api/browse                ?path=  -> {path, parent, entries: [...]}, each entry
                                      {name, path, dir, size, modified}; no path: the roots
    GET    /api/browse/file           ?path=  the file itself
    input:
    POST   /api/input/move            {dx, dy}
    POST   /api/input/click           {button: left|right|middle, double?}
    POST   /api/input/scroll          {amount}   (120 = one notch up)
    POST   /api/input/key             {key}      see remote.KEYS
    POST   /api/input/text            {text}
    screenshot:
    GET    /api/screenshot            ?width=  -> image/jpeg
"""

import platform
from dataclasses import dataclass, field
from pathlib import Path
from typing import Annotated, Any

from fastapi import Depends, FastAPI, File, Header, HTTPException, Query, Request, UploadFile
from fastapi.responses import FileResponse, JSONResponse, Response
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
from .remote import (
    BUTTONS,
    KEYS,
    MAX_NOTE_CHARS,
    MAX_TYPE_CHARS,
    AppLauncher,
    FileBrowser,
    NoteBox,
    RemoteInput,
    RemoteUnsupported,
    Screenshots,
)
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
    notes: NoteBox | None = None
    apps: AppLauncher = field(default_factory=AppLauncher)
    browser: FileBrowser = field(default_factory=FileBrowser)
    input: RemoteInput = field(default_factory=RemoteInput)
    screenshots: Screenshots = field(default_factory=Screenshots)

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
        if self.notes is not None:
            caps.append("notes")
        if self.apps.available:
            caps.append("apps")
        caps.append("browse")
        if self.input.available:
            caps.append("input")
        if self.screenshots.available:
            caps.append("screenshot")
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


class CodeRemoteBody(BaseModel):
    folder: str = Field(max_length=1000)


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


class NoteBody(BaseModel):
    text: str = Field(min_length=1, max_length=MAX_NOTE_CHARS)
    title: str = Field(default="", max_length=100)
    open: bool = False


class LaunchBody(BaseModel):
    id: str = Field(max_length=64)


class MoveBody(BaseModel):
    dx: int = Field(ge=-4000, le=4000)
    dy: int = Field(ge=-4000, le=4000)


class ClickBody(BaseModel):
    button: str = Field(default="left", max_length=10)
    double: bool = False


class ScrollBody(BaseModel):
    amount: int = Field(ge=-2400, le=2400)


class KeyBody(BaseModel):
    key: str = Field(max_length=20)


class TextBody(BaseModel):
    text: str = Field(min_length=1, max_length=MAX_TYPE_CHARS)


def create_app(state: AppState | None = None) -> FastAPI:
    if state is None:
        from .paths import data_dir, downloads_dir

        state = AppState(PairingManager(data_dir() / "devices.json"), downloads_dir())
        state.code = CodeRunner(CodeFolders(data_dir() / "code_folders.json"))
        state.notes = NoteBox(Path.home() / "Documents" / "UltiLauncher Notes")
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

    @app.post("/api/code/remote")
    def code_remote(body: CodeRemoteBody, _: Auth) -> dict[str, Any]:
        try:
            session = code_runner().start_remote(body.folder)
        except CodeError as exc:
            raise HTTPException(exc.status, exc.message) from exc
        return session.summary()

    @app.get("/api/code/sessions/{session_id}")
    def code_get(session_id: str, _: Auth) -> dict[str, Any]:
        session = code_runner().get(session_id)
        if session is None:
            raise HTTPException(404, "No such session")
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

    # --- Remote: notes, apps, files, input, screenshot -----------------------------------

    @app.post("/api/notes")
    def save_note(body: NoteBody, _: Auth) -> dict[str, str]:
        if state.notes is None:
            raise HTTPException(501, "Notes are not set up on this PC")
        path = state.notes.save(body.text, body.title, body.open)
        if state.notifier.available:
            title = body.title or "Note from your phone"
            state.notifier.post("UltiLauncher", title, body.text[:200], f"note:{path.name}")
        return {"name": path.name}

    @app.get("/api/apps")
    def list_apps(_: Auth) -> dict[str, Any]:
        return {"apps": [{"id": a.id, "name": a.name} for a in state.apps.list()]}

    @app.post("/api/apps/launch")
    def launch_app(body: LaunchBody, _: Auth) -> dict[str, str]:
        try:
            app_ = state.apps.launch(body.id)
        except OSError as exc:
            raise HTTPException(502, "The PC could not open that app") from exc
        if app_ is None:
            raise HTTPException(404, "No such app")
        return {"name": app_.name}

    @app.get("/api/browse")
    def browse(
        _: Auth, path: Annotated[str | None, Query(max_length=1000)] = None
    ) -> dict[str, Any]:
        def entry(e) -> dict[str, Any]:
            return {
                "name": e.name,
                "path": e.path,
                "dir": e.is_dir,
                "size": e.size,
                "modified": e.modified,
            }

        if not path:
            roots = [entry(e) for e in state.browser.roots()]
            return {"path": "", "parent": None, "entries": roots}
        try:
            folder = state.browser.resolve(path)
            entries = state.browser.list(path)
        except ValueError as exc:
            raise HTTPException(400, str(exc)) from exc
        except FileNotFoundError as exc:
            raise HTTPException(404, "No such folder") from exc
        except PermissionError as exc:
            raise HTTPException(403, "Windows won't let the companion open that folder") from exc
        parent = str(folder.parent) if folder.parent != folder else ""
        return {"path": str(folder), "parent": parent, "entries": [entry(e) for e in entries]}

    @app.get("/api/browse/file")
    def browse_file(path: Annotated[str, Query(max_length=1000)], _: Auth) -> FileResponse:
        try:
            target = state.browser.file(path)
        except ValueError as exc:
            raise HTTPException(400, str(exc)) from exc
        except FileNotFoundError as exc:
            raise HTTPException(404, "No such file") from exc
        return FileResponse(target, filename=target.name, media_type="application/octet-stream")

    def remote_input(action) -> dict[str, str]:
        try:
            action()
        except RemoteUnsupported as exc:
            raise HTTPException(501, str(exc)) from exc
        except ValueError as exc:
            raise HTTPException(400, "Unknown button or key") from exc
        return {"status": "ok"}

    @app.post("/api/input/move")
    def input_move(body: MoveBody, _: Auth) -> dict[str, str]:
        return remote_input(lambda: state.input.move(body.dx, body.dy))

    @app.post("/api/input/click")
    def input_click(body: ClickBody, _: Auth) -> dict[str, str]:
        if body.button not in BUTTONS:
            raise HTTPException(400, "button is left, right or middle")
        return remote_input(lambda: state.input.click(body.button, body.double))

    @app.post("/api/input/scroll")
    def input_scroll(body: ScrollBody, _: Auth) -> dict[str, str]:
        return remote_input(lambda: state.input.scroll(body.amount))

    @app.post("/api/input/key")
    def input_key(body: KeyBody, _: Auth) -> dict[str, str]:
        if body.key not in KEYS:
            raise HTTPException(400, "Unknown key")
        return remote_input(lambda: state.input.key(body.key))

    @app.post("/api/input/text")
    def input_text(body: TextBody, _: Auth) -> dict[str, str]:
        return remote_input(lambda: state.input.type_text(body.text))

    @app.get("/api/screenshot")
    def screenshot(_: Auth, width: Annotated[int, Query(ge=320, le=3840)] = 1920) -> Response:
        try:
            data = state.screenshots.take(width)
        except RemoteUnsupported as exc:
            raise HTTPException(501, str(exc)) from exc
        return Response(data, media_type="image/jpeg", headers={"Cache-Control": "no-store"})

    return app
