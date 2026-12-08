"""LAN address and MAC (for the phone's Wake-on-LAN) of this PC."""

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
