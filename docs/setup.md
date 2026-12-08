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

The Claude tile opens claude.ai inside the launcher and uses your Claude login. Sign in with email: Google blocks "Continue with Google" inside embedded browsers. It stays available as "claude.ai in launcher" next to the API chat below.

## Claude API key

Claude chat inside the launcher talks to Anthropic's API directly, so it needs your own API key. Without a key the Claude tile keeps opening claude.ai as before.

1. Go to <https://console.anthropic.com/settings/keys> (the Anthropic Console; it is a separate account from claude.ai) and create a key. Add a little credit under Billing.
2. In the launcher: Launcher options → Claude, or the Claude tile → expand → "Add API key". Paste the key, tap **Test key** (a free call that only checks the key), then **Save**.
3. Pick the model (Opus 5.5, Sonnet 5.5 or Haiku 5.5) and effort (Low to Max) from the chip on the composer, or set the defaults in the same screen.

Things to know:

- **Billing:** usage is billed to your Anthropic API account at API prices, not covered by a claude.ai Pro or Max subscription. Higher effort and bigger attachments use more tokens.
- **Where it is stored:** the key is encrypted with an Android Keystore key (AES-256-GCM) in the app's private storage, is excluded from backups, is never logged, and is sent only to api.anthropic.com. "Remove key" deletes it.
- **Chats and projects are local.** They are JSON files in the app's private storage (not synced, lost on uninstall). claude.ai chats and projects can't be synced into the launcher: Anthropic has no public API for them. Use "Open in Claude app" or "claude.ai in launcher" for those.
- **Attachments:** images (JPEG, PNG, GIF, WebP, up to 5 MB each) and PDFs (up to 20 MB). Local projects can also pin text files (up to 400 KB). Pinned files are sent with every message in the project.
- **Not included:** claude.ai artifacts, scheduled tasks and Claude Code sessions (PC link, phase 7) are not part of API chat.
