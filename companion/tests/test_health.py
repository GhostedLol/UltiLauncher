from fastapi.testclient import TestClient

from ultilauncher_companion import __version__
from ultilauncher_companion.app import create_app


def test_health_reports_version():
    client = TestClient(create_app())
    response = client.get("/api/health")
    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "ok"
    assert body["version"] == __version__
