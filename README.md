# UltiLauncher

A custom Android home-screen launcher for the Pixel 8 Pro, with Claude, Google, Microsoft and PC tiles, plus a small Windows companion app.

- `app/`: Android launcher (Kotlin, Jetpack Compose, Material 3, Hilt)
- `companion/`: Windows PC companion (Python 3.12, FastAPI, PyInstaller)
- `docs/`: [design spec](docs/design-spec.md), [setup guide](docs/setup.md), [mockups](docs/mockups/), [build plan](docs/build-prompt.md), [phase plan](docs/phase-plan.md)

Status: phase 3 of 10 (customisable tiles, expand transformations, mini Claude, messages hub, themes, categorised app drawer). Next: phases 3.1–3.5 (tab bar, own browser, shade and workspace rework), see [docs/phase-plan.md](docs/phase-plan.md).

## Install the APK

1. On the phone, open the repo's **Releases** page and download `UltiLauncher-vX.Y.Z.apk`.
   Before the first release, use a preview build: **Actions → Android → latest run on `main` → Artifacts → `ultilauncher-preview-apk`** (unzip it first). Preview builds run at release speed; `ultilauncher-debug-apk` is much slower and only for debugging.
2. Open the APK and allow "Install unknown apps" for your browser or Files app when asked.

Debug builds install as a separate app (`…ultilauncher.debug`) next to the release.

## Set it as the home app

Settings → Apps → Default apps → Home app → **UltiLauncher** (or **UltiLauncher Debug** for CI builds).
To go back, pick **Pixel Launcher** in the same place.

## PC companion

Phase 1 ships only a health-check server. Full pairing, status, clipboard, files and power control arrive in phase 6.

- Download `UltiLauncherCompanion.exe` from **Releases**, or run from source:

  ```powershell
  cd companion
  py -3.12 -m pip install -e .
  py -3.12 -m ultilauncher_companion
  ```

- It listens on `127.0.0.1:8765` for now: http://127.0.0.1:8765/api/health

## Build locally (optional)

JDK 21 and Android SDK platform 37.2:

```bash
./gradlew assembleDebug testDebugUnitTest lintDebug
```

Releases are built by GitHub Actions when a `v*` tag is pushed; see [docs/setup.md](docs/setup.md#release-signing) for the signing secrets.
