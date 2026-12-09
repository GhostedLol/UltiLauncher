import pytest
from fastapi.testclient import TestClient

from ultilauncher_companion.app import AppState, create_app
from ultilauncher_companion.pairing import PairingManager
from ultilauncher_companion.power import PowerController


class FakeClipboard:
    def __init__(self) -> None:
        self.text = "from the pc"

    def get(self) -> str:
        return self.text

    def set(self, text: str) -> None:
        self.text = text


class Clock:
    def __init__(self) -> None:
        self.now = 1_000_000.0

    def __call__(self) -> float:
        return self.now


@pytest.fixture
def clock() -> Clock:
    return Clock()


@pytest.fixture
def commands() -> list[list[str]]:
    return []


@pytest.fixture
def state(tmp_path, clock, commands) -> AppState:
    inbox = tmp_path / "inbox"
    inbox.mkdir()
    return AppState(
        pairing=PairingManager(tmp_path / "devices.json", clock=clock),
        inbox=inbox,
        clipboard=FakeClipboard(),
        power=PowerController(runner=lambda args: commands.append(list(args)), supported=True),
        status_fn=lambda: {"hostname": "test-pc"},
        max_upload_bytes=1024,
    )


@pytest.fixture
def client(state) -> TestClient:
    return TestClient(create_app(state))


@pytest.fixture
def token(client, state) -> str:
    key = state.pairing.new_key()
    response = client.post("/api/pair", json={"key": key, "device_name": "Pixel"})
    assert response.status_code == 200
    return response.json()["token"]


@pytest.fixture
def auth(token) -> dict[str, str]:
    return {"Authorization": f"Bearer {token}"}
