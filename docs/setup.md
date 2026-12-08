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

## Build types

| Build | App name | Speed | Use |
|---|---|---|---|
| `preview` | UltiLauncher Preview | Release speed (R8, not debuggable) | Day-to-day testing |
| `debug` | UltiLauncher Debug | Slow (debuggable Compose) | Debugging only |
| `release` | UltiLauncher | Release | Tagged `v*` builds |

Without the release secrets, CI signs preview and debug builds with a cached debug key. If Android says "App not installed" when updating, uninstall the old copy first. Adding the four release secrets above makes every preview build install over the last one.

## Permissions and access

Asked only when a tile needs them:

| What | Why | Where |
|---|---|---|
| Notification access | Messages, Notifications, Gmail row, Now playing | Tile's "Allow" or Launcher options → Access |
| Calendar | Events on the Google tile | Tap the calendar row |
| Approximate location | Weather tile | Tap the weather tile |

If Android blocks notification access as a "restricted setting" (sideloaded apps): Settings → Apps → UltiLauncher → ⋮ → Allow restricted settings, then try again.

## Mini Claude

The Claude tile opens claude.ai inside the launcher and uses your Claude login. Sign in with email: Google blocks "Continue with Google" inside embedded browsers. In-app API chat is phase 5.

## Passwords and cookies

Launcher options → Browser → Passwords / Import cookies.

**Password vault.** Logins are encrypted on the phone with a hardware-backed Keystore key that needs your fingerprint, face or screen lock (a screen lock must be set). One unlock stays valid for about two minutes and the vault locks again when you leave the screen. Passwords are copied to the clipboard as "sensitive" and cleared after a minute. Nothing is synced anywhere, and `allowBackup` is off, so a new phone starts empty (import again).

**Getting your Chrome passwords in.** Chrome on Android has no export. Use either:
- Desktop Chrome: `chrome://password-manager/settings` → Export passwords, then copy the CSV to the phone; or
- Google Password Manager (passwords.google.com, or Android Settings → Google → Autofill with Google → Google Password Manager → Settings → Export passwords).

In the app: Passwords → Import CSV. Rows are matched on site + username, so importing twice doesn't create duplicates. The CSV is plain text: the app offers to delete it right after import (if the file provider doesn't allow that, delete it in Files). Export CSV is available too, behind a fresh unlock.

**Autofill.** Passwords → Autofill → set UltiLauncher as the autofill service. It then offers an "Unlock UltiLauncher passwords" suggestion in other apps and in the launcher's browser, and proposes saving new logins. Matching is by exact site, then the same registered domain, never across sites, and never onto plain http for an https login. In the launcher's browser the page can also be filled directly with `PasswordFiller` (see `browser/passwords/PasswordFiller.kt`). Not implemented: Android 14+ Credential Manager (`CredentialProviderService`) for passwords. It needs a second, separate selection UI and its own entry model, while Autofill already covers passwords in apps and WebView; passkeys are out of scope.

**Cookies from Chrome: what is and isn't possible.** Chrome on Android does not expose its cookie jar to other apps, and its data folder is unreadable without root. So the launcher cannot read or live-sync Chrome's cookies. What works: on a computer, export cookies with an "Export cookies" browser extension (Netscape `cookies.txt` or JSON with `domain, name, value, path, secure, httpOnly, expirationDate, sameSite`), copy the file to the phone and use Import cookies. They are written into the launcher browser's WebView cookie jar. The file holds live logged-in sessions in plain text: delete it afterwards (the app offers to). Google blocks sign-in inside embedded WebViews, so cookies imported for google.com may still be rejected; sign in to Google services in Chrome itself.

