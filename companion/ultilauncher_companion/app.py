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
"""

import platform
from dataclasses import dataclass, field
from pathlib import Path
from typing import Annotated, Any

from fastapi import Depends, FastAPI, File, Header, HTTPException, Request, UploadFile
from fastapi.responses import FileResponse, JSONResponse
from pydantic import BaseModel, Field

from . import __version__
from .clipboard import (
    MAX_CLIPBOARD_CHARS,
    ClipboardBackend,
    ClipboardUnavailable,
    PyperclipBackend,
)
from .files import (
    MAX_UPLOAD_BYTES,
    Outbox,
    TooLarge,
    sanitize_filename,
    save_stream,
    unique_path,
)
from .pairing import Device, PairingManager, RateLimited
from .power import COMMANDS, PowerController, PowerUnsupported
from .sysinfo import collect_status

PROTOCOL = 1
# Phase 7 adds names here (claude-code, notifications, media, open-url, scrcpy, ...).
CAPABILITIES = ["status", "clipboard", "files", "power"]


@dataclass
class AppState:
    pairing: PairingManager
    inbox: Path
    outbox: Outbox = field(default_factory=Outbox)
    clipboard: ClipboardBackend = field(default_factory=PyperclipBackend)
    power: PowerController = field(default_factory=PowerController)
    status_fn: Any = collect_status
    max_upload_bytes: int = MAX_UPLOAD_BYTES


class PairRequest(BaseModel):
    key: str = Field(max_length=200)
    device_name: str = Field(default="Phone", max_length=100)


class ClipboardBody(BaseModel):
    text: str = Field(max_length=MAX_CLIPBOARD_CHARS)


class PowerBody(BaseModel):
    confirm: bool = False


def create_app(state: AppState | None = None) -> FastAPI:
    if state is None:
        from .paths import data_dir, downloads_dir

        state = AppState(PairingManager(data_dir() / "devices.json"), downloads_dir())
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
                "capabilities": CAPABILITIES,
            }
        )

    @app.get("/api/version")
    def version(_: Auth) -> dict[str, Any]:
        return {"version": __version__, "protocol": PROTOCOL, "capabilities": CAPABILITIES}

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

    return app
