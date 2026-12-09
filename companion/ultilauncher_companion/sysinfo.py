"""Status snapshot: CPU, RAM, drives, GPU (nvidia-smi when present), uptime."""

import platform
import shutil
import subprocess  # noqa: S404
import time
from collections.abc import Callable
from typing import Any

import psutil

GPU_QUERY = "name,temperature.gpu,utilization.gpu,memory.used,memory.total"


def _num(text: str) -> float | None:
    try:
        return float(text)
    except ValueError:
        return None  # "[N/A]" and friends


def parse_nvidia_smi(output: str) -> dict[str, Any] | None:
    """Parse `--query-gpu=GPU_QUERY --format=csv,noheader,nounits`; first GPU only."""
    for line in output.strip().splitlines():
        parts = [p.strip() for p in line.split(",")]
        if len(parts) != 5:
            continue
        return {
            "name": parts[0],
            "temperature_c": _num(parts[1]),
            "utilization_percent": _num(parts[2]),
            "memory_used_mb": _num(parts[3]),
            "memory_total_mb": _num(parts[4]),
        }
    return None


def read_gpu() -> dict[str, Any] | None:
    exe = shutil.which("nvidia-smi")
    if not exe:
        return None
    try:
        result = subprocess.run(  # noqa: S603
            [exe, f"--query-gpu={GPU_QUERY}", "--format=csv,noheader,nounits"],
            capture_output=True,
            text=True,
            timeout=3,
            check=False,
        )
    except (OSError, subprocess.SubprocessError):
        return None
    return parse_nvidia_smi(result.stdout) if result.returncode == 0 else None


def read_drives() -> list[dict[str, Any]]:
    drives = []
    for part in psutil.disk_partitions(all=False):
        if "cdrom" in part.opts or not part.fstype:
            continue
        try:
            usage = psutil.disk_usage(part.mountpoint)
        except OSError:
            continue
        drives.append(
            {
                "mount": part.mountpoint,
                "total_bytes": usage.total,
                "free_bytes": usage.free,
                "percent_used": usage.percent,
            }
        )
    return drives


def collect_status(gpu: Callable[[], dict[str, Any] | None] = read_gpu) -> dict[str, Any]:
    mem = psutil.virtual_memory()
    return {
        "hostname": platform.node(),
        "os": f"{platform.system()} {platform.release()}",
        "cpu_percent": psutil.cpu_percent(interval=None),
        "ram": {"total_bytes": mem.total, "used_bytes": mem.used, "percent": mem.percent},
        "drives": read_drives(),
        "gpu": gpu(),
        "uptime_seconds": int(time.time() - psutil.boot_time()),
        "time": int(time.time()),
    }
