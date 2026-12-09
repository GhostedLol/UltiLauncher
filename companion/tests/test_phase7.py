import io
import threading

import pytest
from fastapi.testclient import TestClient

from ultilauncher_companion.app import create_app
from ultilauncher_companion.claude_code import CodeRunner, build_command
from ultilauncher_companion.codefolders import CodeFolders, FolderNotAllowed
from ultilauncher_companion.media import MediaController
from ultilauncher_companion.mirror import MirrorController, parse_mdns_port
from ultilauncher_companion.notify import Notifier
from ultilauncher_companion.openurl import UrlOpener, validate_url


class FakeProc:
    def __init__(self, output: str, code: int = 0) -> None:
        self.stdin = io.StringIO()
        self.stdin.close = lambda: None  # type: ignore[method-assign]
        self.stdout = io.StringIO(output)
        self.code = code
        self.terminated = False
        self.release = threading.Event()
        self.release.set()

    def wait(self) -> int:
        self.release.wait(5)
        return self.code

    def terminate(self) -> None:
        self.terminated = True
        self.release.set()

    def poll(self):
        return None if not self.terminated and self.code is None else 0


class FakeBackend:
    available = True

    def __init__(self) -> None:
        self.shown: list[tuple[str, str, str]] = []

    def show(self, app, title, text):
        self.shown.append((app, title, text))


@pytest.fixture
def repo(tmp_path):
    root = tmp_path / "repos"
    (root / "proj").mkdir(parents=True)
    return root


@pytest.fixture
def spawned():
    return []


@pytest.fixture
def folders(tmp_path, repo):
    f = CodeFolders(tmp_path / "folders.json")
    f.add(repo)
    return f


@pytest.fixture
def runner(folders, spawned):
    def spawner(args, cwd):
        proc = FakeProc('{"type":"system"}\nplain line\n')
        spawned.append((list(args), cwd, proc))
        return proc

    return CodeRunner(folders, spawner=spawner, locate=lambda: "/usr/bin/claude")


@pytest.fixture
def api(state, runner):
    state.code = runner
    state.notifier = Notifier(FakeBackend())
    return state


def wait_done(client, auth, sid):
    for _ in range(50):
        body = client.get(f"/api/code/sessions/{sid}/events?after=0&wait=1", headers=auth).json()
        if body["status"] != "running":
            return body
    raise AssertionError("never finished")


def test_folder_allowlist(folders, repo, tmp_path):
    assert folders.resolve_allowed(str(repo / "proj")) == (repo / "proj").resolve()
    with pytest.raises(FolderNotAllowed):
        folders.resolve_allowed(str(tmp_path))
    with pytest.raises(FolderNotAllowed):
        folders.resolve_allowed(str(repo / ".." / "repos2"))
    with pytest.raises(FolderNotAllowed):
        folders.resolve_allowed(str(repo / "proj" / ".." / ".." / ".."))
    assert folders.remove(str(repo.resolve()))
    with pytest.raises(FolderNotAllowed):
        folders.resolve_allowed(str(repo / "proj"))


def test_build_command_has_no_task():
    cmd = build_command("claude", "opus", "plan")
    assert cmd[:2] == ["claude", "-p"]
    assert "--output-format" in cmd and "--verbose" in cmd
    assert cmd[-2:] == ["--model", "opus"]


def test_code_session_flow(api, client, auth, repo, spawned):
    folder = str((repo / "proj").resolve())
    r = client.post(
        "/api/code/sessions", json={"task": "-fix it; rm -rf /", "folder": folder}, headers=auth
    )
    assert r.status_code == 200
    sid = r.json()["id"]
    body = wait_done(client, auth, sid)
    assert body["status"] == "done"
    assert [e["text"] for e in body["events"]] == ['{"type":"system"}', "plain line"]
    assert body["next"] == 2
    again = client.get(f"/api/code/sessions/{sid}/events?after=1", headers=auth).json()
    assert [e["n"] for e in again["events"]] == [2]
    listed = client.get("/api/code/sessions", headers=auth).json()["sessions"]
    assert listed[0]["id"] == sid and listed[0]["exit_code"] == 0
    args, cwd, _ = spawned[0]
    assert "rm -rf" not in " ".join(args)  # task goes via stdin only
    assert cwd == folder


def test_code_rejects_bad_folder_and_model(api, client, auth, tmp_path, repo):
    r = client.post("/api/code/sessions", json={"task": "x", "folder": str(tmp_path)}, headers=auth)
    assert r.status_code == 403
    r = client.post(
        "/api/code/sessions",
        json={"task": "x", "folder": str(repo / "proj"), "model": "a b;c"},
        headers=auth,
    )
    assert r.status_code == 400
    assert client.get("/api/code/folders", headers=auth).json()["folders"][0]["name"] == "repos"


def test_code_stop_and_missing(api, client, auth, repo, folders, spawned):
    proc = FakeProc("")
    proc.release.clear()
    api.code = CodeRunner(folders, spawner=lambda a, c: proc, locate=lambda: "claude")
    sid = client.post(
        "/api/code/sessions", json={"task": "x", "folder": str(repo / "proj")}, headers=auth
    ).json()["id"]
    assert client.post(f"/api/code/sessions/{sid}/stop", headers=auth).json()["stopped"] is True
    assert proc.terminated
    assert client.post("/api/code/sessions/nope/stop", headers=auth).status_code == 404


def test_code_without_claude(api, client, auth, repo, folders):
    api.code = CodeRunner(folders, locate=lambda: None)
    r = client.post(
        "/api/code/sessions", json={"task": "x", "folder": str(repo / "proj")}, headers=auth
    )
    assert r.status_code == 501
    assert "claude-code" not in api.capabilities()


def test_notifications_dedupe_and_rate_limit(api, client, auth):
    backend = api.notifier.backend
    body = {"app": "Chat", "title": "Hi", "text": "yo", "key": "k1"}
    assert client.post("/api/notifications", json=body, headers=auth).json() == {"result": "shown"}
    assert client.post("/api/notifications", json=body, headers=auth).json() == {
        "result": "duplicate"
    }
    assert len(backend.shown) == 1
    codes = [
        client.post("/api/notifications", json={**body, "key": f"x{i}"}, headers=auth).status_code
        for i in range(10)
    ]
    assert 429 in codes


def test_notifications_unavailable(api, client, auth):
    api.notifier = Notifier(type("B", (), {"available": False, "show": lambda *a: None})())
    r = client.post("/api/notifications", json={"key": "a"}, headers=auth)
    assert r.status_code == 501
    assert "notifications" not in api.capabilities()


def test_media(api, client, auth):
    keys, volumes = [], []
    api.media = MediaController(
        send_key=keys.append, set_volume=volumes.append, supported=True, volume_supported=True
    )
    assert client.post("/api/media/playpause", headers=auth).status_code == 200
    assert client.post("/api/media/mute", headers=auth).status_code == 200
    assert keys == [0xB3, 0xAD]
    assert client.post("/api/media/volume", json={"level": 40}, headers=auth).status_code == 200
    assert volumes == [40]
    assert client.post("/api/media/volume", json={"level": 101}, headers=auth).status_code == 422
    assert client.post("/api/media/explode", headers=auth).status_code == 404
    assert "media" in api.capabilities()


def test_media_unsupported(api, client, auth):
    api.media = MediaController(supported=False)
    assert client.post("/api/media/next", headers=auth).status_code == 501
    assert client.post("/api/media/volume", json={"level": 5}, headers=auth).status_code == 501


@pytest.mark.parametrize(
    ("url", "ok"),
    [
        ("https://example.com/a?b=1", True),
        ("http://example.com", True),
        ("file:///etc/passwd", False),
        ("javascript:alert(1)", False),
        ("ms-settings:", False),
        ("https://", False),
        ("https://exa mple.com", False),
        ("", False),
    ],
)
def test_validate_url(url, ok):
    assert (validate_url(url) is not None) is ok


def test_open_endpoint(api, client, auth):
    opened = []
    api.opener = UrlOpener(lambda u: opened.append(u) or True)
    assert client.post("/api/open", json={"url": "https://x.org"}, headers=auth).status_code == 200
    assert opened == ["https://x.org"]
    assert client.post("/api/open", json={"url": "calc.exe"}, headers=auth).status_code == 400
    assert opened == ["https://x.org"]


def test_parse_mdns_port():
    out = "List of discovered mdns services\nphone\t_adb-tls-connect._tcp.\t192.168.1.5:41234\n"
    assert parse_mdns_port(out, "192.168.1.5") == 41234
    assert parse_mdns_port(out, "192.168.1.6") is None


class FakeScrcpyProc:
    def __init__(self) -> None:
        self.alive = True

    def poll(self):
        return None if self.alive else 0

    def terminate(self):
        self.alive = False


def make_mirror(connect_output="connected to 192.168.1.5:41234", scrcpy="/bin/scrcpy"):
    calls, procs = [], []

    def run(args, timeout):
        calls.append(list(args))
        if args[1] == "mdns":
            return 0, "x\t_adb-tls-connect._tcp.\t192.168.1.5:41234"
        return 0, connect_output

    def popen(args):
        calls.append(list(args))
        procs.append(FakeScrcpyProc())
        return procs[-1]

    return MirrorController(run, popen, lambda: scrcpy, lambda s: "/bin/adb"), calls, procs


def test_mirror_start_status_stop(api, client, auth):
    api.mirror, calls, _ = make_mirror()
    r = client.post("/api/mirror/start", json={"phone_ip": "192.168.1.5"}, headers=auth)
    assert r.status_code == 200 and r.json()["running"] is True
    assert ["/bin/adb", "connect", "192.168.1.5:41234"] in calls
    assert calls[-1] == ["/bin/scrcpy", "--serial", "192.168.1.5:41234"]
    assert client.get("/api/mirror/status", headers=auth).json()["running"] is True
    again = client.post("/api/mirror/start", json={"phone_ip": "192.168.1.5"}, headers=auth)
    assert again.status_code == 409
    assert client.post("/api/mirror/stop", headers=auth).json() == {"stopped": True}
    assert client.get("/api/mirror/status", headers=auth).json()["running"] is False


def test_mirror_errors(api, client, auth):
    api.mirror, _, _ = make_mirror(scrcpy=None)
    r = client.post("/api/mirror/start", json={"phone_ip": "192.168.1.5"}, headers=auth)
    assert r.status_code == 501 and "scrcpy" in r.json()["detail"]
    assert "scrcpy" not in api.capabilities()
    api.mirror, _, _ = make_mirror(connect_output="failed to connect")
    r = client.post(
        "/api/mirror/start", json={"phone_ip": "192.168.1.5", "port": 5555}, headers=auth
    )
    assert r.status_code == 502
    for bad in ("8.8.8.8", "127.0.0.1", "not-an-ip"):
        r = client.post("/api/mirror/start", json={"phone_ip": bad}, headers=auth)
        assert r.status_code == 400


def test_requires_auth(state):
    c = TestClient(create_app(state))
    assert c.post("/api/open", json={"url": "https://x.org"}).status_code == 401
    assert c.get("/api/code/sessions").status_code == 401


def test_remote_control_link(api, client, auth, repo, folders, spawned):
    def spawner(args, cwd):
        proc = FakeProc("Starting...\nOpen https://claude.ai/code/session_abc123 to continue\n")
        spawned.append((list(args), cwd, proc))
        return proc

    api.code = CodeRunner(folders, spawner=spawner, locate=lambda: "/usr/bin/claude")
    folder = str((repo / "proj").resolve())
    r = client.post("/api/code/remote", json={"folder": folder}, headers=auth)
    assert r.status_code == 200
    sid = r.json()["id"]
    assert r.json()["kind"] == "remote"
    wait_done(client, auth, sid)
    got = client.get(f"/api/code/sessions/{sid}", headers=auth).json()
    assert got["url"] == "https://claude.ai/code/session_abc123"
    assert spawned[0][0] == ["/usr/bin/claude", "remote-control"]
    assert client.get("/api/code/sessions/nope", headers=auth).status_code == 404
    bad = client.post("/api/code/remote", json={"folder": "/etc"}, headers=auth)
    assert bad.status_code == 403
