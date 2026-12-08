# Setup guide

## Phone

1. Install the APK (see [README](../README.md#install-the-apk)).
2. Settings → Apps → Default apps → Home app → UltiLauncher.

Later phases add their own steps here (Google Cloud, Microsoft sign-in, permissions).

## Release signing

Tagged builds (`v*`) are signed with your own keystore, kept only in GitHub Actions secrets.

1. Create a keystore once, on your PC (JDK `keytool`). Keep this file and its passwords backed up somewhere safe: losing it means future updates can't install over the old app.

   ```bash
   keytool -genkeypair -v -keystore ultilauncher-release.jks -alias ultilauncher \
     -keyalg RSA -keysize 4096 -validity 10000
   ```

2. Base64-encode it:
   - Windows PowerShell: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("ultilauncher-release.jks")) | Set-Clipboard`
   - macOS/Linux: `base64 -w0 ultilauncher-release.jks`

3. GitHub → repo → Settings → Secrets and variables → Actions → New repository secret:

   | Secret | Value |
   |---|---|
   | `RELEASE_KEYSTORE_BASE64` | the base64 text |
   | `RELEASE_KEYSTORE_PASSWORD` | keystore password |
   | `RELEASE_KEY_ALIAS` | `ultilauncher` |
   | `RELEASE_KEY_PASSWORD` | key password |

4. Release: create a tag `v1.0.0` on `main` (GitHub → Releases → Draft a new release → new tag). Actions attaches the signed APK and the companion `.exe`.

## PC companion

Phase 1: runs a local health-check server only (see [README](../README.md#pc-companion)). Pairing, TLS and the tray app arrive in phase 6.
