# Changelog

All notable changes to UltiLauncher. Versions follow [semantic versioning](https://semver.org/).

## [Unreleased] (1.1.0)

Polish pass to make the launcher feel like a whole OS, in the Claude apps' look.

### Round 4: Claude without an API key, compact shade, sturdier bar
- **No Anthropic API features.** Removed in-launcher chat, projects, model picker, notification summaries, the API key screens and the welcome step. The Claude tile, Ask Claude and search hand-offs use claude.ai in the launcher; "Screenshot to Claude" hands the picture to the Claude app.
- **Shade is compact.** The Claude bar and Launcher options are now one slim row each. Toggles are icon-only (four across) and the shade resets once to the new default: Wi-Fi, Bluetooth, torch, hotspot, Do Not Disturb, rotate, location, airplane, sound, battery saver, dark theme and battery temperature. Add or swap any toggle from the tile's settings.
- The shade no longer repeats the time (status row and home already show it). The status row is hidden on the home screen.
- **Editing tiles is by touch.** Hold a tile and drag it (others move aside, it snaps); drag an edge to resize. Edit mode now shows just a settings, move and remove pill instead of seven buttons. Same on home, For you and the shade.
- **Shade over other apps** uses your theme and fonts (it showed the default terracotta before), the same toggles and brightness slider as the launcher's shade, rounded corners and a grab handle on the bar.
- **Bar over other apps stays put:** a status bar that Android reports as hidden no longer hides the bar while the launcher is itself hiding Android's bar (this made the bar and shade stop working when Android's own were switched off). A short hide is ignored, a dropped overlay window is put back, and Home no longer depends on Android's Home key. Launcher options shows why the bar is hidden.
- Not possible without system rights: making other apps shrink to make room for the bar. Android only lets the system reserve screen space, so the bar still sits over the top of apps.

### Look and feel
- New default **Claude** theme: warm charcoal and terracotta, serif headings, matching the Claude desktop and phone apps. The other themes stay in Launcher options.
- **Wallpaper** behind home, apps and workspace (opt-in), with a dim slider and a shortcut to Android's wallpaper picker.
- **Icon shapes**: squircle, circle, rounded or square.
- **Notification dots** on app icons in the drawer, favourites, search and app folders.
- Home **blurs** behind search and the quick panel; the panel is slightly see-through, like Android's own.
- Tiles and icons **dip when pressed** and spring back; apps **open from their icon** (scale-up launch animation).
- **Battery** percent and glyph under the clock (the status bar is hidden on home).
- **At a glance** line under the date: the next event within three hours, or what's playing. Tap to open it.

### New features
- **First-run welcome**: set as home app, pick a theme and wallpaper, grant access, add a Claude key, and a tips page. Replay it from Launcher options.
- **Search answers**: a calculator (`12*(3+4)`, `15% of 80`, `200 + 15%`; tap to copy) and system settings shortcuts (type `wifi`, `battery`, `bluetooth`…).
- **Hidden apps**: long-press an app → Hide from apps; unhide in Launcher options.
- **Recent** apps card at the top of the drawer.
- **Double tap** on empty home: lock the screen (default), search, Ask Claude, quick panel, or off. Locking needs the "UltiLauncher controls" accessibility service (renamed from "UltiLauncher tab bar"; the same service still draws the tab bar over other apps).
- **Backup and restore** of layout and settings to a JSON file. API keys, passwords, authenticator codes and sign-ins are never included.
- Claude full view: **Code sessions** now opens the PC's Claude Code sessions when a PC is paired.
- "Default home app" asks with Android's role prompt instead of opening Settings.

### Fixes after the first phone test
- **Never stuck without navigation:** Android's shade, recents and nav bar are now switched off only while the launcher is on screen, or in other apps while the "UltiLauncher controls" overlay is running (it then always shows the tab bar with Home, and a swipe down from the top edge opens the launcher's quick panel). If the launcher dies, the Shizuku service clears the restrictions immediately.
- Favourites: the purple outline is gone; each favourite sits in a soft see-through frame, with no bar behind the row.
- Cold start: no app icon on the splash, and the window uses your theme colour (and wallpaper choice) from the first frame.

### Not yet verified on a device
- Everything above compiles and the new logic is unit-tested, but none of it has been run on a phone yet. The ones to watch are the launch animation (some ROMs ignore it), blur performance with live web tiles, and the wallpaper on/off switch.

### Tiles
- **Any tile size**: drag a tile's edge to any width (1-4) and height (1-8 rows), not just the presets.
- **Cog on every tile**: hold a tile, tap the cog for its size (width/height steppers), **Fit to content** (auto height) and its own options.
- Favourites sit in a larger frame in your icon shape, with no bar behind the row.

- **Fit to content** now sizes width as well as height.
- Messages tile: choose which apps it shows (tile cog).

### Status row, shade and tabs (round 3)
- **Status row** at the very top of the launcher and over other apps: time and notification icons on the left, mobile signal, Wi-Fi and battery on the right. It covers the system status bar, so the tab bar sits right at the top with no gap. It steps aside in fullscreen apps (video, games).
- **Shade has two stops**: a short pull-down rests half way and shows the notifications; pulling further opens the full shade. A short swipe up from either puts it back. Pull from anywhere on the status row (or tap it); the home grab handle still works.
- **Shade over other apps**: pulling down the status row in any app opens an overlay shade with notifications, quick toggles and a shortcut to the launcher's full shade.
- **Tabs**: with more than four tabs the bar shows icons only (swipe up on one to close it). Switching is more reliable: keyboards and popups no longer count as "the app in front", tapping a tab always works, and if the app isn't in front a moment later it is relaunched.
- **Pairing a PC**: the QR scan and the pairing steps no longer crash the app when Play services, the scanner or the PC's answer misbehave; errors show as a message instead. Release builds keep the scanner's classes.
- **Now Playing full player** (3.9): tap the artwork to open it. Large artwork, seek bar, previous/next, the app's own buttons (shuffle, repeat…), queue, volume, output picker and "Open app", tinted from the artwork.
- **Menus are bottom sheets** (3.7, part): the dropdown menus now open as bottom sheets like the Claude app's.
- **Shortcuts** (3.8, part): Video and Microsoft tiles let you pick and order their app shortcuts in the tile cog.

### Tab bar and Shizuku task tabs
- Fixed the bar floating below the top of the screen over other apps, and launches from the bar going through the launcher entry point. A failed launch no longer removes the tab.
- Swiping down from the top edge in other apps opens the launcher shade without Shizuku.
- Tab bar moved to the top, just under the status bar, both in the launcher and over other apps. It replaces the Home pill and Home icon at the top of Claude, expanded tiles and browser tabs (their titles and actions stay).
- Over other apps the bar marks the app in front as the active tab, ignores taps on it, hides on the lock screen and follows rotation.
- The shade's notification tiles take no space when there are no notifications (they still show while editing).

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
