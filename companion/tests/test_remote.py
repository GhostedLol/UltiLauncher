from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from ultilauncher_companion.app import create_app
from ultilauncher_companion.notify import Notifier
from ultilauncher_companion.remote import (
    AppLauncher,
    FileBrowser,
    NoteBox,
    RemoteInput,
    Screenshots,
)


class FakeInput:
    supported = True

    def __init__(self) -> None:
        self.calls: list[tuple] = []

    def move(self, dx, dy):
        self.calls.append(("move", dx, dy))

    def click(self, button, double):
        self.calls.append(("click", button, double))

    def scroll(self, amount):
        self.calls.append(("scroll", amount))

    def key(self, name):
        self.calls.append(("key", name))

    def type_text(self, text):
        self.calls.append(("text", text))


@pytest.fixture
def remote(state, tmp_path):
    opened: list[Path] = []
    start = tmp_path / "start"
    (start / "Games").mkdir(parents=True)
    (start / "Steam.lnk").write_text("x")
    (start / "Games" / "Minecraft.lnk").write_text("x")
    (start / "Uninstall Steam.lnk").write_text("x")
    files = tmp_path / "files"
    (files / "sub").mkdir(parents=True)
    (files / "a.txt").write_text("hello")
    (files / ".hidden").write_text("x")
    fake_input = FakeInput()
    # No real Windows toasts in tests (they fail off the main thread on CI).
    state.notifier = Notifier(type("NoToast", (), {"available": False, "show": lambda *a: None})())
    state.notes = NoteBox(tmp_path / "notes", opener=opened.append)
    state.apps = AppLauncher(roots=lambda: [start], opener=opened.append)
    state.browser = FileBrowser(roots=lambda: [files])
    state.input = RemoteInput(fake_input)
    state.screenshots = Screenshots(grab=lambda w, q: b"\xff\xd8jpeg", available=True)
    return {"opened": opened, "files": files, "input": fake_input, "notes": tmp_path / "notes"}


def test_capabilities(client, auth, remote):
    caps = client.get("/api/version", headers=auth).json()["capabilities"]
    for cap in ("notes", "apps", "browse", "input", "screenshot"):
        assert cap in caps


def test_needs_auth(client, remote):
    assert client.get("/api/apps").status_code == 401
    assert client.get("/api/screenshot").status_code == 401
    assert client.post("/api/input/move", json={"dx": 1, "dy": 1}).status_code == 401


def test_note_saved_and_opened(client, auth, remote):
    response = client.post(
        "/api/notes", json={"text": "buy milk", "title": "List", "open": True}, headers=auth
    )
    assert response.status_code == 200
    saved = list(remote["notes"].iterdir())
    assert len(saved) == 1 and saved[0].read_text() == "buy milk"
    assert remote["opened"] == saved


def test_apps_list_and_launch(client, auth, remote):
    apps = client.get("/api/apps", headers=auth).json()["apps"]
    assert [a["name"] for a in apps] == ["Minecraft", "Steam"]
    steam = next(a for a in apps if a["name"] == "Steam")
    assert client.post("/api/apps/launch", json={"id": steam["id"]}, headers=auth).json() == {
        "name": "Steam"
    }
    assert remote["opened"][-1].name == "Steam.lnk"
    assert client.post("/api/apps/launch", json={"id": "nope"}, headers=auth).status_code == 404


def test_browse(client, auth, remote):
    roots = client.get("/api/browse", headers=auth).json()
    assert roots["entries"][0]["dir"] is True
    folder = client.get("/api/browse", params={"path": str(remote["files"])}, headers=auth).json()
    assert [e["name"] for e in folder["entries"]] == ["sub", "a.txt"]
    file_path = str(remote["files"] / "a.txt")
    assert (
        client.get("/api/browse/file", params={"path": file_path}, headers=auth).content == b"hello"
    )
    assert client.get("/api/browse", params={"path": "relative"}, headers=auth).status_code == 400
    missing = str(remote["files"] / "missing")
    assert client.get("/api/browse/file", params={"path": missing}, headers=auth).status_code == 404


def test_input(client, auth, remote):
    assert client.post("/api/input/move", json={"dx": 5, "dy": -3}, headers=auth).status_code == 200
    assert (
        client.post("/api/input/click", json={"button": "right"}, headers=auth).status_code == 200
    )
    assert client.post("/api/input/scroll", json={"amount": -120}, headers=auth).status_code == 200
    assert client.post("/api/input/key", json={"key": "enter"}, headers=auth).status_code == 200
    assert client.post("/api/input/text", json={"text": "hi"}, headers=auth).status_code == 200
    assert client.post("/api/input/key", json={"key": "rm -rf"}, headers=auth).status_code == 400
    assert client.post("/api/input/click", json={"button": "nose"}, headers=auth).status_code == 400
    assert remote["input"].calls == [
        ("move", 5, -3),
        ("click", "right", False),
        ("scroll", -120),
        ("key", "enter"),
        ("text", "hi"),
    ]


def test_screenshot(client, auth, remote):
    response = client.get("/api/screenshot", headers=auth)
    assert response.status_code == 200
    assert response.headers["content-type"] == "image/jpeg"


def test_unsupported_input(state, tmp_path):
    class Off(FakeInput):
        supported = False

    state.input = RemoteInput(Off())
    state.screenshots = Screenshots(grab=lambda w, q: b"", available=False)
    client = TestClient(create_app(state))
    key = state.pairing.new_key()
    token = client.post("/api/pair", json={"key": key}).json()["token"]
    headers = {"Authorization": f"Bearer {token}"}
    caps = client.get("/api/version", headers=headers).json()["capabilities"]
    assert "input" not in caps and "screenshot" not in caps
    assert (
        client.post("/api/input/move", json={"dx": 1, "dy": 1}, headers=headers).status_code == 501
    )
    assert client.get("/api/screenshot", headers=headers).status_code == 501
