"""Media keys and master volume. Windows only; the key sender is injectable for tests.

Now-playing (GlobalSystemMediaTransportControls through winsdk) is intentionally not
implemented: it needs the heavy winsdk dependency and bundling it makes the exe much larger.
"""

import sys
from collections.abc import Callable

VK = {
    "playpause": 0xB3,
    "next": 0xB0,
    "previous": 0xB1,
    "volume_up": 0xAF,
    "volume_down": 0xAE,
    "mute": 0xAD,
}
ACTIONS = tuple(VK)
KEYEVENTF_KEYUP = 0x0002


class MediaUnsupported(Exception):
    pass


def _send_key(vk: int) -> None:
    import ctypes

    user32 = ctypes.windll.user32  # type: ignore[attr-defined]
    user32.keybd_event(vk, 0, 0, 0)
    user32.keybd_event(vk, 0, KEYEVENTF_KEYUP, 0)


def _set_volume(level: int) -> None:
    from pycaw.pycaw import AudioUtilities

    speakers = AudioUtilities.GetSpeakers()
    endpoint = getattr(speakers, "EndpointVolume", None)
    if endpoint is None:  # older pycaw returns a raw IMMDevice
        from ctypes import POINTER, cast

        from comtypes import CLSCTX_ALL
        from pycaw.pycaw import IAudioEndpointVolume

        iface = speakers.Activate(IAudioEndpointVolume._iid_, CLSCTX_ALL, None)
        endpoint = cast(iface, POINTER(IAudioEndpointVolume))
    endpoint.SetMasterVolumeLevelScalar(level / 100.0, None)


def _volume_available() -> bool:
    try:
        import pycaw.pycaw  # noqa: F401
    except Exception:  # noqa: BLE001
        return False
    return True


class MediaController:
    def __init__(
        self,
        send_key: Callable[[int], None] = _send_key,
        set_volume: Callable[[int], None] = _set_volume,
        supported: bool | None = None,
        volume_supported: bool | None = None,
    ) -> None:
        self._send_key = send_key
        self._set_volume = set_volume
        self.supported = sys.platform == "win32" if supported is None else supported
        self.volume_supported = (
            (self.supported and _volume_available())
            if volume_supported is None
            else volume_supported
        )

    def press(self, action: str) -> None:
        if action not in VK:
            raise KeyError(action)
        if not self.supported:
            raise MediaUnsupported("media keys are only available on Windows")
        self._send_key(VK[action])

    def volume(self, level: int) -> None:
        if not 0 <= level <= 100:
            raise ValueError(level)
        if not self.supported or not self.volume_supported:
            raise MediaUnsupported("setting an exact volume needs Windows with the pycaw package")
        self._set_volume(level)
