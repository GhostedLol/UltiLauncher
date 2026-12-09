# Cutting v1.0.0

Nothing here has been done for you: no tag exists and nothing was pushed.

## Before tagging

1. Merge the release branch to `main` and wait for the **Android** and **Companion** workflows on `main` to go green.
2. Make sure the four signing secrets exist (GitHub -> repo -> Settings -> Secrets and variables -> Actions -> Secrets). The release job fails with "Secret RELEASE_KEYSTORE_BASE64 is missing" otherwise. Create the keystore and secrets as described in [setup.md](setup.md#release-signing):

   | Secret | Value |
   |---|---|
   | `RELEASE_KEYSTORE_BASE64` | base64 of `ultilauncher-release.jks` |
   | `RELEASE_KEYSTORE_PASSWORD` | keystore password |
   | `RELEASE_KEY_ALIAS` | `ultilauncher` |
   | `RELEASE_KEY_PASSWORD` | key password |

   Back the keystore up: losing it means later versions cannot update over this one.
3. Optional repository **Variables** `MS_CLIENT_ID` and `GOOGLE_WEB_CLIENT_ID` (see setup.md). Without them the Microsoft and Google tiles say "not configured". Add the release key's SHA-1 to the Google Android OAuth client.
4. Check `CHANGELOG.md` has a `## [1.0.0]` section; its text becomes the release notes.

## Tag

```bash
git checkout main && git pull
git tag -a v1.0.0 -m "UltiLauncher 1.0.0"
git push origin v1.0.0
```

(Or GitHub -> Releases -> Draft a new release -> choose tag `v1.0.0` on `main`.) The tag must be `vMAJOR.MINOR.PATCH`; the build derives versionName `1.0.0` and versionCode `10000` from it. The companion version (`1.0.0` in `companion/pyproject.toml` and `ultilauncher_companion/__init__.py`) is set by hand and should match.

## What CI produces

- **Android** workflow: build, unit tests and lint, then the `release` job builds the R8-shrunk, signed APK and attaches `UltiLauncher-v1.0.0.apk` to the GitHub Release with notes from `CHANGELOG.md`.
- **Companion** workflow: tests on Ubuntu and Windows, then builds the PyInstaller one-file exe and attaches `UltiLauncherCompanion-v1.0.0.exe` to the same release.
- Preview and debug APKs are also uploaded as run artifacts (not attached to the release).

## Install

1. Phone: open the release page, download `UltiLauncher-v1.0.0.apk`, open it, allow "Install unknown apps" for that browser. Then Settings -> Apps -> Default apps -> Home app -> UltiLauncher.
2. PC: download `UltiLauncherCompanion-v1.0.0.exe`, run it (Windows SmartScreen will warn: the exe is not code-signed; More info -> Run anyway), pair from the phone with the tray QR code.
3. Release APK is signed with your release key, so it will not install over a preview or debug build signed with a different key; uninstall those first (the debug and preview builds have different package names and can stay).

## After

Smoke-test on the phone before announcing: launch, sign in to Google/Microsoft if configured, open the browser, send a Claude message, pair the PC. If something crashes only in the release APK, suspect R8 and add a keep rule in `app/proguard-rules.pro`.
