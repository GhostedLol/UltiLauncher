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

A small Windows tray app. The phone talks to it over HTTPS on your home network only; there is no cloud relay.

**Install and first run**

1. Download `UltiLauncherCompanion.exe` from the GitHub release (or the Actions artifact), put it anywhere and run it. Or from source: `cd companion && pip install -e . && python -m ultilauncher_companion`.
2. On first run it creates a self-signed certificate and key in `%APPDATA%\UltiLauncherCompanion` and starts serving on port 8765. A tray icon appears (use `--headless` to run the server without it).
3. Windows Defender Firewall asks whether to allow it. Tick **Private networks only** and untick Public. If you missed the prompt: Windows Security, Firewall, Allow an app, UltiLauncherCompanion, Private only.

**Pair the phone**

1. Tray icon, **Pair phone**: a window shows a QR code, valid for 5 minutes and usable once.
2. On the phone: PC link tile, open it, **Pair PC**, scan the code (Google Code Scanner; needs Google Play services, no camera permission).
3. The code carries the PC's address, a one-time key and the certificate's SHA-256 fingerprint. The phone pins that fingerprint, so only your PC is trusted. The PC stores only a hash of the token it issues.
4. Revoke a phone from the tray: **Paired devices**, **Revoke ...**. On the phone, **Unpair** at the bottom of the PC link view.

**Start with Windows**: tray icon, tick **Start with Windows** (writes `HKCU\Software\Microsoft\Windows\CurrentVersion\Run`, no admin needed).

**Files**: phone to PC lands in `Downloads\UltiLauncher`. PC to phone: tray, **Send file to phone**, then open the PC link view on the phone and tap **Save** (goes to `Download/UltiLauncher`). Share from any Android app with Share, **Send to PC**.

**Power**: lock, sleep, restart and shut down each ask for confirmation on the phone. Sleep uses `SetSuspendState`; if hibernation is enabled Windows may hibernate instead.

**Wake-on-LAN** (the PC must be asleep or off, wired Ethernet works best)

1. BIOS/UEFI: enable "Wake on LAN" / "Power on by PCI-E" (names vary).
2. Windows Device Manager, your network adapter, Power Management: allow this device to wake the computer, and "Only allow a magic packet".
3. Same adapter, Advanced: enable "Wake on Magic Packet". Disable Fast Startup (Power Options) if it fails after a shutdown.
4. On the phone, **Wake PC** sends a magic packet to the broadcast address and the subnet broadcast. Wi-Fi adapters rarely support wake from full shutdown.

**Limits**: same LAN only (no relay, no port forwarding; do not expose port 8765 to the internet). Status polling happens only while the home screen is open. Mirror, Control PC, Media and Open on PC are not built yet (phase 7).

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
