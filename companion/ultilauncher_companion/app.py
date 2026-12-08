"""HTTP API served to the phone. Phase 1: health check only."""

import platform

from fastapi import FastAPI

from . import __version__


def create_app() -> FastAPI:
    app = FastAPI(title="UltiLauncher Companion", version=__version__)

    @app.get("/api/health")
    def health() -> dict[str, str]:
        return {"status": "ok", "version": __version__, "host": platform.node()}

    return app
