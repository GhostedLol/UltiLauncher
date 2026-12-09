"""LAN address and MAC (for the phone's Wake-on-LAN) of this PC."""

import ipaddress
import socket

import psutil


def lan_ip() -> str:
    """The address other devices on the LAN reach us at. No packet is sent."""
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        sock.connect(("10.255.255.255", 1))
        return sock.getsockname()[0]
    except OSError:
        return "127.0.0.1"
    finally:
        sock.close()


def mac_for(ip: str) -> str:
    """MAC of the adapter that owns `ip`, as aa:bb:cc:dd:ee:ff, or '' if unknown."""
    for addrs in psutil.net_if_addrs().values():
        if any(a.family == socket.AF_INET and a.address == ip for a in addrs):
            for a in addrs:
                if a.family == psutil.AF_LINK and a.address:
                    return a.address.replace("-", ":").lower()
    return ""


_TAILSCALE_NET = ipaddress.ip_network("100.64.0.0/10")


def tailscale_ip() -> str | None:
    """This PC's Tailscale (CGNAT 100.64.0.0/10) IPv4 address, or None if Tailscale isn't up."""
    for addrs in psutil.net_if_addrs().values():
        for a in addrs:
            if a.family == socket.AF_INET:
                try:
                    if ipaddress.ip_address(a.address) in _TAILSCALE_NET:
                        return a.address
                except ValueError:
                    continue
    return None


def advertised_ip(mode: str) -> str:
    """Address for the pairing QR. mode: 'lan', 'tailscale', or a literal IPv4 address."""
    mode = (mode or "lan").strip().lower()
    if mode == "lan":
        return lan_ip()
    if mode == "tailscale":
        ip = tailscale_ip()
        if ip is None:
            raise RuntimeError("No Tailscale address found. Is Tailscale running on this PC?")
        return ip
    try:
        return str(ipaddress.IPv4Address(mode))
    except ValueError as exc:
        raise ValueError(f"Invalid address mode: {mode!r} (use lan, tailscale or an IPv4)") from exc
