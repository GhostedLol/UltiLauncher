# Changelog

All notable changes to UltiLauncher. Versions follow [semantic versioning](https://semver.org/).

## [Unreleased]

### Changed
- Tab bar moved to the top, just under the status bar, both in the launcher and over other apps. It replaces the Home pill and Home icon at the top of Claude, expanded tiles and browser tabs (their titles and actions stay).
- Over other apps the bar marks the app in front as the active tab, ignores taps on it, hides on the lock screen and follows rotation.
- The shade's notification tiles take no space when there are no notifications (they still show while editing).

### Added
- Optional Shizuku support (Launcher options → Tab bar → Shizuku): tabs switch to an app's exact task, closing a tab ends the task, and apps swiped away in recents leave the bar. Falls back to relaunching when Shizuku is off or Android refuses. See docs/setup.md.

## [1.0.0]

First release. Built in ten phases; everything below was written and unit-tested in CI, but most of it has not been run on a physical Pixel 8 Pro by the developer yet (see "Not yet verified on a device").

### Launcher
- Home screen of user-configurable tiles (add, remove, resize, reorder), expand-to-full-view transformations, themes, and a categorised app drawer with universal search.
- Favourites row, notifications tile and Device tile (battery, power draw, charge rate, charger type, storage).
- Swipe-down shade and a left Workspace page built on one shared tile surface engine (grid, snapping, drag, resize, minimise).
- Own tab bar and app manager that replace Android's navigation bar and recents (switching is a bring-to-front; stock Android cannot host another app's window).
- Launcher options screen with safe mode for the tab bar.

### Browser
- Built-in browser (registers as a browser): tabs, omnibox with suggestions, bookmarks, history, find in page, desktop site, downloads, incognito, popup blocking.
- Ad blocker using EasyList and EasyPrivacy, refreshed when older than four days (no background job).
- Password vault (Keystore-backed, biometric unlock, Chrome CSV import) with an autofill service; Chrome cookie import from an export file (live sync from Chrome is not possible without root).
- One shared WebView pool for mini Claude, web tiles and browser tabs, bounded to six live browser tabs.

### Claude
- Claude chat over the Anthropic API with your own key (stored encrypted on the phone), model and effort selection, projects and streaming replies.
- Mini Claude (claude.ai in a WebView), screenshot-to-Claude, notification summaries, and system Quick Settings tiles.

### Google and Microsoft
- Google sign-in (Credential Manager), Gmail unread and recent Drive files, and an in-app Authenticator (TOTP/HOTP, encrypted, biometric).
- Microsoft sign-in (MSAL) with unread mail and next meeting from Microsoft Graph.
- Both need your own OAuth client IDs; see docs/setup.md.

### PC link and companion
- Windows companion (Python, FastAPI, TLS with certificate pinning, QR pairing): status, clipboard, file transfer, power actions, Claude Code runner, notification mirroring, media control, Open on PC, scrcpy/Moonlight launch.
- Phone-side PC tile, share receiver and Claude Code session screen.

### Polish and release (phase 10)
- Accessibility, motion and haptics passes.
- Battery audit (docs/battery.md): Google refresh timer no longer runs while the launcher is stopped, WebViews pause when the launcher is not in front, PC polling backs off while the PC is offline, Authenticator ticker stops with the activity.
- Release builds use R8 (minify and shrink resources) with conservative keep rules; versionCode derives from the tag (v1.0.0 = 10000).
- Release notes come from this file; the companion `.exe` is attached to the release with the version in its name.

### Not yet verified on a device
- R8-shrunk release APK runtime behaviour (sign-in flows with MSAL and Google, WebView, autofill) was built and linted but not run; if something crashes only in release, the keep rules are the first suspect.
- Battery impact, WebView pause/resume, tab bar and app manager behaviour, usage-access flows, screen capture, Quick Settings tiles and the autofill service.
- Companion `.exe` on Windows (CI builds it; the PyInstaller result has not been run by the developer).
- Google and Microsoft sign-in until you create your own OAuth clients.

### Known limits
- No live sync of Chrome cookies or passwords (needs root); import files instead.
- Other apps' windows cannot be embedded; app tabs bring the app to the front and use app icons rather than thumbnails.
- Targets Pixel 8 Pro (Android 14+, minSdk 31); other devices are untested.
