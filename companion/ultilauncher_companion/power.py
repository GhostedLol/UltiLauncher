"""Power actions. The command runner is injectable so tests never touch the real machine."""

import subprocess  # noqa: S404
import sys
from collections.abc import Callable, Sequence

COMMANDS: dict[str, list[str]] = {
    "lock": ["rundll32.exe", "user32.dll,LockWorkStation"],
    # Sleeps (or hibernates, if Windows is set up that way) via powrprof's SetSuspendState.
    "sleep": ["rundll32.exe", "powrprof.dll,SetSuspendState", "0,1,0"],
    "restart": ["shutdown", "/r", "/t", "5"],
    "shutdown": ["shutdown", "/s", "/t", "5"],
}


class PowerUnsupported(Exception):
    pass


def _run(args: Sequence[str]) -> None:
    subprocess.Popen(list(args))  # noqa: S603


class PowerController:
    def __init__(
        self,
        runner: Callable[[Sequence[str]], None] = _run,
        supported: bool | None = None,
    ) -> None:
        self._runner = runner
        self.supported = sys.platform == "win32" if supported is None else supported

    def execute(self, action: str) -> None:
        if action not in COMMANDS:
            raise KeyError(action)
        if not self.supported:
            raise PowerUnsupported("power actions are only available on Windows")
        self._runner(COMMANDS[action])
