"""Entry point: `python -m ultilauncher_companion` (tray + server) or the packaged .exe."""

import argparse
import os
import sys

from .server import DEFAULT_PORT, Companion


def _ensure_std_streams() -> None:
    """A windowed PyInstaller build has no stdout/stderr, which breaks uvicorn's logging."""
    if sys.stdout is None:
        sys.stdout = open(os.devnull, "w")  # noqa: SIM115
    if sys.stderr is None:
        sys.stderr = open(os.devnull, "w")  # noqa: SIM115


def main() -> None:
    _ensure_std_streams()
    parser = argparse.ArgumentParser(prog="ultilauncher-companion")
    parser.add_argument("--headless", action="store_true", help="server only, no tray icon")
    parser.add_argument("--host", default="0.0.0.0", help="address to listen on (LAN)")  # noqa: S104
    parser.add_argument(
        "--advertise",
        default=None,
        help="address in the pairing QR: lan (default), tailscale, or an IPv4 "
        "(or set ULTILAUNCHER_ADVERTISE)",
    )
    parser.add_argument("--port", type=int, default=DEFAULT_PORT)
    parser.add_argument(
        "--pair",
        action="store_true",
        help="headless only: print a pairing URI (and QR in the terminal) at start",
    )
    args = parser.parse_args()

    companion = Companion(host=args.host, port=args.port, advertise=args.advertise)
    if args.headless:
        if args.pair:
            uri = companion.new_pairing_uri()
            print("Pairing URI (valid 5 minutes):", uri, flush=True)  # noqa: T201
            import qrcode

            qr = qrcode.QRCode()
            qr.add_data(uri)
            qr.print_ascii(invert=True)
        companion.run()
    else:
        from .tray import run_tray

        run_tray(companion)


if __name__ == "__main__":
    main()
