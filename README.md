# UltiLauncher

A custom Android home-screen launcher for the Pixel 8 Pro, with Claude, Google, Microsoft and PC tiles, plus a small Windows companion app.

- `app/`: Android launcher (Kotlin, Jetpack Compose, Material 3, Hilt)
- `companion/`: Windows PC companion (Python 3.12, FastAPI, PyInstaller)
- `docs/`: [design spec](docs/design-spec.md), [setup guide](docs/setup.md), [mockups](docs/mockups/), [build plan](docs/build-prompt.md), [phase plan](docs/phase-plan.md)

Status: **v1.0.0** (all ten phases), with a 1.1.0 polish pass in progress (Claude theme, wallpaper, welcome flow, search answers, hidden apps, backup; see the changelog). Customisable tiles, shade and workspace, own tab bar and browser (ad blocker, password vault), Claude chat, Google and Microsoft tiles, Authenticator, and the Windows PC link with Claude Code runner. Most of it is built and unit-tested in CI but not yet proven on a device; see [CHANGELOG.md](CHANGELOG.md) for details and limits, [docs/battery.md](docs/battery.md) for the battery audit and [docs/release.md](docs/release.md) for cutting a release.

## Install the APK

1. On the phone, open the repo's **Releases** page and download `UltiLauncher-vX.Y.Z.apk`.
   Before the first release, use a preview build: **Actions → Android → latest run on `main` → Artifacts → `ultilauncher-preview-apk`** (unzip it first). Preview builds run at release speed; `ultilauncher-debug-apk` is much slower and only for debugging.
2. Open the APK and allow "Install unknown apps" for your browser or Files app when asked.

Debug builds install as a separate app (`…ultilauncher.debug`) next to the release.

## Set it as the home app

Settings → Apps → Default apps → Home app → **UltiLauncher** (or **UltiLauncher Debug** for CI builds).
To go back, pick **Pixel Launcher** in the same place.

## PC companion

Pairing (QR, pinned TLS), status, clipboard, files, power control, Claude Code runner, notification mirroring and media control. Setup is in [docs/setup.md](docs/setup.md).

- Download `UltiLauncherCompanion-vX.Y.Z.exe` from **Releases**, or run from source:

  ```powershell
  cd companion
  py -3.12 -m pip install -e .
  py -3.12 -m ultilauncher_companion
  ```

- It runs in the system tray and serves HTTPS on port 8765 (home network only); pair from the phone with the tray's QR code.

## Build locally (optional)

JDK 21 and Android SDK platform 37.2:

```bash
./gradlew assembleDebug testDebugUnitTest lintDebug
```

Releases are built by GitHub Actions when a `v*` tag is pushed; see [docs/setup.md](docs/setup.md#release-signing) for the signing secrets.
