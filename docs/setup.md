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

## Google (Gmail, Drive, Authenticator)

Calendar needs nothing but the Calendar permission. Unread Gmail and recent Drive files need you to sign in with Google, which needs your own free Google Cloud project (Google requires every app to have an OAuth client; none is shipped with this repo). The launcher asks for read-only access:

- `gmail.metadata`: unread count and the newest sender and subject. It cannot read message bodies (narrower than `gmail.readonly`).
- `drive.metadata.readonly`: file names, types and links. It cannot read file contents.

Nothing is stored except your email and name (encrypted). Access tokens are never saved.

### 1. Create the project and enable the APIs

1. Open <https://console.cloud.google.com/> and sign in with the Google account you use on the phone.
2. Top bar → project picker → **New project** → name `UltiLauncher` → **Create**, then select it.
3. Menu (☰) → **APIs & Services** → **Library**. Search **Gmail API** → **Enable**. Go back, search **Google Drive API** → **Enable**.

### 2. OAuth consent screen

1. ☰ → **APIs & Services** → **OAuth consent screen** (or **Google Auth Platform** → **Branding** in the newer console) → **Get started**.
2. App name `UltiLauncher`, user support email = yours → **Next**. Audience: **External** → **Next**. Contact email = yours → agree → **Create**.
3. **Audience** (or **OAuth consent screen → Test users**) → leave publishing status **Testing** → **Add users** → add your own Gmail address → **Save**. (Testing mode is fine for personal use; sign-in will show an "unverified app" warning you can click through. Testing-mode permissions expire after 7 days: reconnect in Launcher options if the tiles say "Allow".)
4. **Data Access** (or **Scopes**) → **Add or remove scopes** → paste into "Manually add scopes":
   `https://www.googleapis.com/auth/gmail.metadata`
   `https://www.googleapis.com/auth/drive.metadata.readonly`
   → **Add to table** → **Update** → **Save**.

### 3. OAuth client IDs

Create **one Web client** and **one Android client per build you install**.

1. ☰ → **APIs & Services** → **Credentials** → **Create credentials** → **OAuth client ID**.
2. **Web client**: Application type **Web application**, name `UltiLauncher web` → **Create**. Copy the **Client ID** (ends in `.apps.googleusercontent.com`). This is your `GOOGLE_WEB_CLIENT_ID`. It is not a secret, but it is kept out of git. Ignore the client secret.
3. **Android clients**: **Create credentials** → **OAuth client ID** → Application type **Android**, once for each package name below, each with the SHA-1 of the key that signs that build:

   | Build | Package name |
   |---|---|
   | release (tagged `v*`) | `io.github.ghostedlol.ultilauncher` |
   | debug | `io.github.ghostedlol.ultilauncher.debug` |
   | preview | `io.github.ghostedlol.ultilauncher.preview` |

   Android clients have no ID to copy anywhere: Google matches the app by package name + SHA-1 at runtime. Wait a few minutes after creating them.

### 4. Find the SHA-1 fingerprints

- **Release / any build signed with your release key**: on your PC, `keytool -list -v -keystore ultilauncher-release.jks -alias ultilauncher` and copy the `SHA1:` line.
- **CI preview and debug builds**: when the release secrets aren't set, CI signs with a cached debug key. Open the latest run of the **Android** workflow on GitHub → **Build, test, lint** → step **Print signing certificate SHA-1 (for Google OAuth)** and copy the `SHA1:` line. (That step only runs on pushes to `main`, tags and manual runs, not on pull requests.) With the four release secrets set, preview and debug use your release key, so one SHA-1 serves all three package names. If the cache is evicted, CI generates a new debug key and you must update the SHA-1.
- **Local debug build**: `keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android`.

### 5. Give the app the Web client ID

The ID is read at build time as `GOOGLE_WEB_CLIENT_ID` (empty by default; then Launcher options shows "Google sign-in isn't configured").

- **CI**: GitHub → repo → Settings → Secrets and variables → Actions → **Variables** tab → **New repository variable** → name `GOOGLE_WEB_CLIENT_ID`, value = the Web client ID. The workflow passes it to Gradle. Re-run the workflow.
- **Local build**: add `GOOGLE_WEB_CLIENT_ID=...apps.googleusercontent.com` to `local.properties` (git-ignored) or `~/.gradle/gradle.properties`, or set it as an environment variable.

### 6. Connect

Launcher options → **Google** → **Google account** → choose your account → **Allow** the Gmail and Drive access. The Google tile then shows unread mail with the latest sender and your most recently opened Drive file. **Disconnect** forgets the account on the phone; to fully revoke, remove UltiLauncher at <https://myaccount.google.com/permissions>.

### Authenticator

Launcher options → **Google** → **Authenticator** (or the Authenticator row on the Google tile). The first time, set a screen lock if you have none.

1. In the Google Authenticator app: ⋮ → **Transfer accounts** → **Export accounts**, pick accounts, and a QR code appears. (Large exports use several QR codes: scan each one.)
2. In UltiLauncher: **Scan QR** (Google's code scanner opens; no camera permission is needed) and scan it. Ordinary `otpauth://` QR codes from other sites work too.

Codes are stored in a file encrypted with a separate Android Keystore key that requires your fingerprint or screen lock; they are decrypted only in memory while the viewer is open and are hidden from screenshots. Tap a code to copy it (marked sensitive so the clipboard preview hides it); long-press to remove. Time-based (TOTP) and counter-based (HOTP, tap the refresh button for the next code) entries work; SHA-1/256/512 and 6 or 8 digits. MD5 entries are skipped. If you remove your lock screen, Android deletes the key and the codes become unreadable: the viewer offers a reset, then re-import. Keep Google Authenticator (or other backup codes) until you've confirmed the codes match.
