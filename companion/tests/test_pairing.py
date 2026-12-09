import json

import pytest

from ultilauncher_companion.pairing import (
    KEY_TTL_SECONDS,
    PairingManager,
    hash_token,
    pairing_uri,
)


def pair(client, key, name="Pixel"):
    return client.post("/api/pair", json={"key": key, "device_name": name})


def test_good_key_returns_token_and_stores_only_hash(client, state, tmp_path):
    key = state.pairing.new_key()
    response = pair(client, key)
    assert response.status_code == 200
    body = response.json()
    token = body["token"]
    assert len(token) >= 40
    assert body["protocol"] == 1
    assert "files" in body["capabilities"]
    stored = (tmp_path / "devices.json").read_text()
    assert token not in stored
    assert hash_token(token) in stored
    assert json.loads(stored)[0]["name"] == "Pixel"


def test_key_is_single_use(client, state):
    key = state.pairing.new_key()
    assert pair(client, key).status_code == 200
    assert pair(client, key).status_code == 403


def test_expired_key_rejected(client, state, clock):
    key = state.pairing.new_key()
    clock.now += KEY_TTL_SECONDS + 1
    assert pair(client, key).status_code == 403


def test_wrong_key_rejected_and_does_not_burn_real_key(client, state):
    key = state.pairing.new_key()
    assert pair(client, "nope").status_code == 403
    assert pair(client, key).status_code == 200


def test_no_active_key_rejects_empty_key(client):
    assert pair(client, "").status_code == 403


def test_pairing_attempts_are_rate_limited(client, state, clock):
    state.pairing.new_key()
    codes = [pair(client, f"guess{i}").status_code for i in range(7)]
    assert codes[:5] == [403] * 5
    assert codes[5:] == [429, 429]
    clock.now += 61
    assert pair(client, "again").status_code == 403


def test_new_key_replaces_old(client, state):
    old = state.pairing.new_key()
    new = state.pairing.new_key()
    assert pair(client, old).status_code == 403
    assert pair(client, new).status_code == 200


def test_revoke_invalidates_token(client, state, auth):
    assert client.get("/api/version", headers=auth).status_code == 200
    device = state.pairing.devices()[0]
    assert state.pairing.revoke(device.id)
    assert client.get("/api/version", headers=auth).status_code == 401


def test_devices_survive_restart(tmp_path, clock):
    store = tmp_path / "d.json"
    first = PairingManager(store, clock=clock)
    token = first.redeem(first.new_key(), "Pixel")
    second = PairingManager(store, clock=clock)
    assert token is not None
    assert second.verify(token) is not None
    assert second.verify("x" + token) is None


def test_pairing_uri_fields():
    uri = pairing_uri("192.168.1.5", 8765, "k", "ab" * 32, "My PC", "aa:bb:cc:dd:ee:ff")
    assert uri.startswith("ultilauncher-pair://?")
    for part in ("h=192.168.1.5", "p=8765", "k=k", "n=My+PC", "m=aa%3Abb%3Acc%3Add%3Aee%3Aff"):
        assert part in uri


@pytest.mark.parametrize("header", [None, "", "Bearer", "Bearer wrong", "Basic abc"])
def test_auth_required(client, header):
    headers = {"Authorization": header} if header is not None else {}
    for method, path in [
        ("get", "/api/status"),
        ("get", "/api/version"),
        ("get", "/api/clipboard"),
        ("get", "/api/files"),
        ("post", "/api/power/lock"),
    ]:
        assert getattr(client, method)(path, headers=headers).status_code == 401, path


def test_advertised_ip_modes(monkeypatch):
    from ultilauncher_companion import netinfo

    assert netinfo.advertised_ip("192.168.1.9") == "192.168.1.9"
    monkeypatch.setattr(netinfo, "tailscale_ip", lambda: "100.101.102.103")
    assert netinfo.advertised_ip("tailscale") == "100.101.102.103"
    monkeypatch.setattr(netinfo, "tailscale_ip", lambda: None)
    with pytest.raises(RuntimeError):
        netinfo.advertised_ip("tailscale")
    with pytest.raises(ValueError):
        netinfo.advertised_ip("nope")
