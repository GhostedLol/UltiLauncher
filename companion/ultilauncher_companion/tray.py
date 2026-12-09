"""System tray UI: pair a phone, send files, manage devices, start with Windows, quit.

pystray and tkinter are imported lazily so the rest of the package (and its tests) work
on machines without a display.
"""

import threading
from pathlib import Path
from typing import Any

import qrcode
from PIL import Image, ImageDraw

from . import autostart
from .pairing import KEY_TTL_SECONDS
from .server import Companion


def render_qr(uri: str, size: int = 360) -> Image.Image:
    qr = qrcode.QRCode(error_correction=qrcode.constants.ERROR_CORRECT_M, box_size=8, border=3)
    qr.add_data(uri)
    qr.make(fit=True)
    image = qr.make_image(fill_color="black", back_color="white").convert("RGB")
    return image.resize((size, size), Image.NEAREST)


def tray_icon_image() -> Image.Image:
    image = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    draw = ImageDraw.Draw(image)
    draw.rounded_rectangle((4, 4, 60, 60), radius=16, fill=(167, 139, 250, 255))
    draw.rounded_rectangle((20, 16, 44, 48), radius=6, fill=(29, 21, 48, 255))
    return image


def _run_window(build: Any) -> None:
    """Run a tkinter window in its own thread (pystray owns the main thread)."""
    threading.Thread(target=build, daemon=True).start()


def show_pairing_window(companion: Companion) -> None:
    def build() -> None:
        import tkinter as tk

        from PIL import ImageTk

        root = tk.Tk()
        try:
            uri = companion.new_pairing_uri()
        except (RuntimeError, ValueError) as exc:
            from tkinter import messagebox

            root.withdraw()
            messagebox.showerror("Pair phone - UltiLauncher", str(exc), parent=root)
            root.destroy()
            return
        root.title("Pair phone - UltiLauncher")
        root.resizable(False, False)
        root.attributes("-topmost", True)
        photo = ImageTk.PhotoImage(render_qr(uri), master=root)
        tk.Label(root, text="Open UltiLauncher on your phone, PC link, Pair PC.", pady=8).pack()
        tk.Label(root, image=photo).pack(padx=16)
        status = tk.Label(root, text="", pady=8)
        status.pack()

        def tick() -> None:
            left = companion.state.pairing.key_valid_seconds()
            if left <= 0:
                status.config(text="This code has been used or expired. Close and open it again.")
                return
            status.config(
                text=f"Waiting for the phone... code valid for {left // 60}:{left % 60:02d}"
            )
            root.after(1000, tick)

        def on_change() -> None:
            root.after(0, root.destroy)

        companion.state.pairing.on_change.append(on_change)
        tick()
        root.after(KEY_TTL_SECONDS * 1000, root.destroy)
        root.mainloop()
        if on_change in companion.state.pairing.on_change:
            companion.state.pairing.on_change.remove(on_change)
        companion.state.pairing.cancel_key()  # a closed window must not leave a live key

    _run_window(build)


def pick_files_to_send(companion: Companion) -> None:
    def build() -> None:
        import tkinter as tk
        from tkinter import filedialog

        root = tk.Tk()
        root.withdraw()
        root.attributes("-topmost", True)
        chosen = filedialog.askopenfilenames(title="Send file to phone", parent=root)
        root.destroy()
        for name in chosen:
            companion.state.outbox.add(Path(name))

    _run_window(build)


def pick_code_folder(companion: Companion) -> None:
    def build() -> None:
        import tkinter as tk
        from tkinter import filedialog

        root = tk.Tk()
        root.withdraw()
        root.attributes("-topmost", True)
        chosen = filedialog.askdirectory(title="Allow Claude Code in this folder", parent=root)
        root.destroy()
        if chosen:
            companion.code_folders.add(chosen)

    _run_window(build)


def run_tray(companion: Companion) -> None:
    """Start the server in the background and run the tray icon until Quit."""
    import pystray

    companion.start()

    def pair(_icon: Any, _item: Any) -> None:
        show_pairing_window(companion)

    def send(_icon: Any, _item: Any) -> None:
        pick_files_to_send(companion)

    def toggle_autostart(_icon: Any, _item: Any) -> None:
        autostart.set_enabled(not autostart.is_enabled())

    def quit_app(icon: Any, _item: Any) -> None:
        icon.stop()

    def revoke(device_id: str) -> Any:
        def action(_icon: Any, _item: Any) -> None:
            companion.state.pairing.revoke(device_id)

        return action

    def revoke_all(_icon: Any, _item: Any) -> None:
        companion.state.pairing.revoke_all()

    def devices_menu() -> Any:
        devices = companion.state.pairing.devices()
        if not devices:
            yield pystray.MenuItem("No paired phones", None, enabled=False)
            return
        for device in devices:
            yield pystray.MenuItem(f"Revoke {device.name}", revoke(device.id))
        yield pystray.Menu.SEPARATOR
        yield pystray.MenuItem("Revoke all", revoke_all)

    def add_code_folder(_icon: Any, _item: Any) -> None:
        pick_code_folder(companion)

    def remove_code_folder(folder: str) -> Any:
        def action(_icon: Any, _item: Any) -> None:
            companion.code_folders.remove(folder)

        return action

    def code_folders_menu() -> Any:
        yield pystray.MenuItem("Add folder...", add_code_folder)
        folders = companion.code_folders.list()
        if folders:
            yield pystray.Menu.SEPARATOR
        for folder in folders:
            yield pystray.MenuItem(f"Remove {folder}", remove_code_folder(folder))

    def set_advertise(mode: str) -> Any:
        def action(_icon: Any, _item: Any) -> None:
            companion.advertise = mode

        return action

    def advertise_is(mode: str) -> Any:
        return lambda _item: companion.advertise == mode

    menu = pystray.Menu(
        pystray.MenuItem("Pair phone", pair, default=True),
        pystray.MenuItem(
            "Pair over",
            pystray.Menu(
                pystray.MenuItem(
                    "Local network", set_advertise("lan"), checked=advertise_is("lan"), radio=True
                ),
                pystray.MenuItem(
                    "Tailscale",
                    set_advertise("tailscale"),
                    checked=advertise_is("tailscale"),
                    radio=True,
                ),
            ),
        ),
        pystray.MenuItem("Send file to phone", send),
        pystray.MenuItem("Code folders...", pystray.Menu(code_folders_menu)),
        pystray.MenuItem("Paired devices", pystray.Menu(devices_menu)),
        pystray.Menu.SEPARATOR,
        pystray.MenuItem(
            "Start with Windows",
            toggle_autostart,
            checked=lambda _item: autostart.is_enabled(),
            visible=autostart.is_supported(),
        ),
        pystray.MenuItem("Quit", quit_app),
    )
    icon = pystray.Icon("UltiLauncherCompanion", tray_icon_image(), "UltiLauncher Companion", menu)
    try:
        icon.run()
    finally:
        companion.stop()
