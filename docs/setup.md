# Setup guide

## Phone

1. Install the APK (see [README](../README.md#install-the-apk)).
2. Settings → Apps → Default apps → Home app → UltiLauncher.

Later phases add their own steps here (Google Cloud, Microsoft sign-in, permissions).

## Microsoft sign-in (Outlook unread, Teams meetings)

The Microsoft tile signs in with MSAL and reads your unread count and next Teams meeting from Microsoft Graph (`User.Read`, `Mail.Read`, `Calendars.Read`, read-only). It needs your own free Azure app registration. Without one the tile and Launcher options say "not set up".

### 1. Register the app

1. Go to <https://portal.azure.com> and sign in (any Microsoft account works; you don't need a paid subscription).
2. Search "Microsoft Entra ID" and open it, then **App registrations** in the left menu, then **New registration**.
3. Name: `UltiLauncher`. Supported account types: **Accounts in any organizational directory (Any Microsoft Entra ID tenant - Multitenant) and personal Microsoft accounts (e.g. Skype, Xbox)**. Leave Redirect URI empty. Click **Register**.
4. On the Overview page copy **Application (client) ID**. This is your `MS_CLIENT_ID`.

### 2. Get each build's signature hash

The hash identifies the key that signed the APK, so debug, preview and release builds each have their own. Easiest: install the build, open **Launcher options, Accounts, Microsoft account** (it says "Not set up" until the client ID is built in) and tap it. The package name and signature hash are copied to the clipboard; paste them somewhere.

Or compute it on your PC:

```bash
keytool -exportcert -alias ultilauncher -keystore ultilauncher-release.jks | openssl sha1 -binary | openssl base64
```

For the cached CI debug key use `-alias androiddebugkey -keystore ~/.android/debug.keystore` (password `android`).

### 3. Add each build as an Android platform

For each package name you install (`io.github.ghostedlol.ultilauncher`, `io.github.ghostedlol.ultilauncher.debug`, `io.github.ghostedlol.ultilauncher.preview`):

1. In the app registration: **Authentication**, then **Add a platform**, then **Android**.
2. Package name: the one above. Signature hash: the hash from step 2 (Base64, as copied). Click **Configure**, then **Done**. For further packages, open the Android platform again and add another package name and hash (or repeat **Add a platform** if the portal offers it).
3. The portal shows a redirect URI like `msauth://io.github.ghostedlol.ultilauncher/<url-encoded hash>`. The app builds the same URI itself; nothing to copy.

### 4. API permissions

**API permissions**, then **Add a permission**, then **Microsoft Graph**, then **Delegated permissions**: tick `User.Read`, `Mail.Read`, `Calendars.Read`, then **Add permissions**. Personal accounts consent when you sign in. Work or school tenants may block user consent: then an admin must click **Grant admin consent** (or approve your request) before sign-in works.

### 5. Put the client ID in the build

- GitHub Actions: repo, Settings, Secrets and variables, Actions, **Variables** tab, New repository variable `MS_CLIENT_ID` = the client ID. The workflow passes it to Gradle as an environment variable.
- Local builds: add `MS_CLIENT_ID=<client id>` to `~/.gradle/gradle.properties` (not the repo), or `export MS_CLIENT_ID=...`.

Rebuild, install, then tap **Connect** on the Microsoft tile (or Launcher options, Accounts, Microsoft account). Tokens are cached by MSAL in app-private storage; "Disconnect" in options clears them.

Notes: sign-in opens in your browser (Custom Tabs), not the Authenticator broker, so tenants that require a managed or compliant device can refuse it. Data refreshes when you return to the home screen, at most once a minute.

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

