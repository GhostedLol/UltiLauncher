import io

import pytest

from ultilauncher_companion.files import sanitize_filename
from ultilauncher_companion.sysinfo import collect_status, parse_nvidia_smi
from ultilauncher_companion.tls import ensure_certificate, fingerprint


def test_version_lists_capabilities(client, auth):
    body = client.get("/api/version", headers=auth).json()
    assert body["protocol"] == 1
    assert {"status", "clipboard", "files", "power"} <= set(body["capabilities"])


def test_status_endpoint_uses_provider(client, auth):
    assert client.get("/api/status", headers=auth).json() == {"hostname": "test-pc"}


def test_collect_status_shape():
    status = collect_status(gpu=lambda: None)
    assert set(status) >= {
        "hostname",
        "os",
        "cpu_percent",
        "ram",
        "drives",
        "gpu",
        "uptime_seconds",
    }
    assert set(status["ram"]) == {"total_bytes", "used_bytes", "percent"}
    assert status["gpu"] is None
    assert status["uptime_seconds"] > 0


def test_parse_nvidia_smi():
    out = "NVIDIA GeForce RTX 4070, 61, 23, 1500, 12282\n"
    assert parse_nvidia_smi(out) == {
        "name": "NVIDIA GeForce RTX 4070",
        "temperature_c": 61.0,
        "utilization_percent": 23.0,
        "memory_used_mb": 1500.0,
        "memory_total_mb": 12282.0,
    }
    assert parse_nvidia_smi("") is None
    assert parse_nvidia_smi("name, [N/A], [N/A], 1, 2")["temperature_c"] is None


def test_clipboard_round_trip(client, auth, state):
    assert client.get("/api/clipboard", headers=auth).json() == {"text": "from the pc"}
    response = client.post("/api/clipboard", headers=auth, json={"text": "hello"})
    assert response.status_code == 200
    assert state.clipboard.text == "hello"


def test_upload_saves_sanitised_name(client, auth, state):
    files = {"file": ("../../evil/..\\x:y.txt", io.BytesIO(b"data"), "text/plain")}
    response = client.post("/api/files", headers=auth, files=files)
    assert response.status_code == 200
    name = response.json()["saved"][0]["name"]
    assert "/" not in name and "\\" not in name and ":" not in name
    assert (state.inbox / name).read_bytes() == b"data"
    assert [p.parent for p in state.inbox.rglob("*") if p.is_file()] == [state.inbox]


def test_upload_does_not_overwrite(client, auth, state):
    for _ in range(2):
        client.post("/api/files", headers=auth, files={"file": ("a.txt", b"x")})
    assert sorted(p.name for p in state.inbox.iterdir()) == ["a (2).txt", "a.txt"]


def test_upload_size_limit(client, auth, state):
    response = client.post("/api/files", headers=auth, files={"file": ("big.bin", b"x" * 2048)})
    assert response.status_code == 413
    assert list(state.inbox.iterdir()) == []


def test_outbox_list_download_and_forget(client, auth, state, tmp_path):
    source = tmp_path / "report.pdf"
    source.write_bytes(b"pdf")
    item = state.outbox.add(source)
    listing = client.get("/api/files", headers=auth).json()["files"]
    assert listing == [{"id": item.id, "name": "report.pdf", "size": 3}]
    download = client.get(f"/api/files/{item.id}", headers=auth)
    assert download.content == b"pdf"
    assert client.delete(f"/api/files/{item.id}", headers=auth).json() == {"removed": True}
    assert client.get(f"/api/files/{item.id}", headers=auth).status_code == 404


@pytest.mark.parametrize(
    ("raw", "expected"),
    [
        ("photo.jpg", "photo.jpg"),
        ("../../etc/passwd", "passwd"),
        ("C:\\Windows\\system32\\cmd.exe", "cmd.exe"),
        ("a<b>c?.txt", "a_b_c_.txt"),
        ("", "file"),
        (None, "file"),
        ("...", "file"),
        ("CON.txt", "_CON.txt"),
        ("trailing. ", "trailing"),
    ],
)
def test_sanitize_filename(raw, expected):
    assert sanitize_filename(raw) == expected


def test_sanitize_long_name_keeps_extension():
    name = sanitize_filename("a" * 300 + ".png")
    assert len(name) <= 120 and name.endswith(".png")


@pytest.mark.parametrize(
    ("action", "command"),
    [
        ("lock", ["rundll32.exe", "user32.dll,LockWorkStation"]),
        ("sleep", ["rundll32.exe", "powrprof.dll,SetSuspendState", "0,1,0"]),
        ("restart", ["shutdown", "/r", "/t", "5"]),
        ("shutdown", ["shutdown", "/s", "/t", "5"]),
    ],
)
def test_power_runs_command_only_when_confirmed(client, auth, commands, action, command):
    assert client.post(f"/api/power/{action}", headers=auth).status_code == 400
    assert client.post(f"/api/power/{action}", headers=auth, json={}).status_code == 400
    assert (
        client.post(f"/api/power/{action}", headers=auth, json={"confirm": False}).status_code
        == 400
    )
    assert commands == []
    assert (
        client.post(f"/api/power/{action}", headers=auth, json={"confirm": True}).status_code == 200
    )
    assert commands == [command]


def test_power_unknown_action(client, auth, commands):
    response = client.post("/api/power/format", headers=auth, json={"confirm": True})
    assert response.status_code == 404
    assert commands == []


def test_power_unsupported_platform(state, auth, client):
    state.power.supported = False
    response = client.post("/api/power/lock", headers=auth, json={"confirm": True})
    assert response.status_code == 501


def test_certificate_generated_once_with_stable_fingerprint(tmp_path):
    cert, key = ensure_certificate(tmp_path)
    first = fingerprint(cert)
    assert len(first) == 64 and first == first.lower()
    cert2, _ = ensure_certificate(tmp_path)
    assert fingerprint(cert2) == first
    assert key.read_bytes().startswith(b"-----BEGIN PRIVATE KEY")
