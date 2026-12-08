# Build prompt: Pixel 8 Pro custom launcher

You are building a custom Android home-screen launcher for my Google Pixel 8 Pro, plus a small Windows companion app for my PC. Do as much as possible yourself. Only stop and ask me for things only I can do (approving sign-ins, pasting an API key, tapping on the phone).

Work GitHub-first: everything lives in a GitHub repo, every change goes through a branch and a pull request, and GitHub Actions builds the APK so I can install it without Android Studio.

## 1. Repo setup (do this first)

- Create a private repo `pixel-launcher` with the `gh` CLI (or use the repo I've attached), with `main` as the default branch.
- Layout:
  - `/app`: Android launcher (Kotlin, Jetpack Compose, Material 3)
  - `/companion`: Windows PC companion (Python 3.12 + FastAPI, packaged with PyInstaller)
  - `/docs`: design spec and setup guide
- Add a `.gitignore` for Android, Python and IDE files. Never commit keys, tokens, `local.properties`, keystores or `google-services.json`.
- GitHub Actions:
  - `android.yml`: on every push/PR, build `assembleDebug`, run unit tests and lint, and upload the APK as an artifact. On a `v*` tag, build a signed release APK (keystore from repo secrets) and attach it to a GitHub Release.
  - `companion.yml`: on push/PR, lint and run the tests; on a `v*` tag, build the Windows `.exe` and attach it to the Release.
- `README.md` covers: what it is, how to install the APK from Releases, how to set it as the default home app, and how to set up the PC companion.
- Work in phases (section 4). One PR per phase, CI green before merging. Write a short PR description saying what changed and how to test it on the phone.

## 2. Design spec (match this closely)

Mockups: the exact source of every final screen is in `docs/mockups/` (attached with this prompt; commit them to the repo in phase 1). Treat them as the pixel reference: match their sizes, spacing, colours, fonts, radii and copy. Live view: https://claude.ai/artifact/NigFUn4zmxwJiyfd4SQASK (the "Final" row).

**How to read the mockup files** (`.dc.html` is a design-canvas format, not a web app to ship):
- Each file is one 412×915 phone screen (the Pixel 8 Pro's size in dp). Use 1 CSS px = 1 dp, and font px = sp.
- All layout and styling is inline `style="…"`. Flex/grid map directly to Compose `Row`/`Column`/`LazyVerticalGrid`; `gap` maps to `Arrangement.spacedBy`.
- `{{ name }}` holes are filled from `renderVals()` in the `<script type="text/x-dc">` block at the bottom of each file, which also holds the list data, icon SVG paths (24×24 viewBox, 1.6–1.9 stroke) and colours.
- `<sc-for list=… as=…>` is a loop and `<sc-if value=…>` a conditional. `<dc-import name="X">` embeds the screen from `X.dc.html`.
- `[Brackets]` mark live data to fill in; never ship them as text.

| File | Screen |
|---|---|
| `FinalHome.dc.html` | Home page 1. Its script holds the tile rectangles, the expand transition (durations, easing, scale), and the Projects/Chat/Code tab and swipe logic. |
| `FinalHomeProjects.dc.html`, `FinalHomeCode.dc.html` | Home with the Projects or Code tab active |
| `FinalClaude.dc.html` | Claude full view (expanded) |
| `FinalGoogle.dc.html` | Google full view (expanded) |
| `FinalPC.dc.html` | PC link full view (expanded) |
| `FinalSearch.dc.html` | Search results (app not installed → Play Store) |
| `FinalShade.dc.html` | Quick panel with Claude + launcher options |

**Look:** the Claude desktop app's dark style with a purple accent. Calm and flat. No outlines on tiles, no pill-button grids, no gradient washes, no emoji. Use plain line icons and text actions; only primary actions (Send, Join, Install) are filled.

**Tokens**

| Token | Value |
|---|---|
| Background | `#1D1D1D` |
| Tile surface | `#252525` |
| Raised input | `#2B2B2B`, 1dp border `#383838` |
| Hairline divider | `#2E2E2E` |
| Text / muted text | `#ECECEC` / `#9A9A9A` |
| Accent (purple) | `#A78BFA`, with dark ink `#1D1530` on top of it |
| Online green | `#7FD3A8` |
| Icon colours | Doc / calendar blue `#7AA2F7`, sheet green `#6CC77A`, slides orange `#E8925B`, form purple `#B39DF5`, mail red `#E57A7A`, board pink `#E88AB8` |
| Fonts | Serif for display (Source Serif 4), Inter for UI. Bundle both via downloadable Google Fonts. |
| Corner radii | Tiles 22dp, inputs 18–20dp, search pill fully round |

**Home screen (page 1)**, top to bottom:

1. **Header:** large serif day number in purple, "Tuesday / December" in serif, clock on the right. A small grab handle at the very top: swiping down opens the quick panel (item 8).
2. **Claude tile** (full width):
   - Three text tabs: **Projects · Chat · Code**, with a 2dp purple underline on the active one. Chat is the default. Swipe left→right for Projects, right→left for Code (HorizontalPager).
   - **Chat:** a composer like the Claude app's: placeholder "How can I help you this evening?", a "+" (attach), mic with a small dropdown arrow, "Opus 5.5 High", and a round purple send button.
   - **Projects:** a list of projects with dates, plus "+ New project".
   - **Code:** a "New session in [project]" composer with "Add folder" and "Opus 5.5 High · Auto", plus a status line "● [session] running on [PC]".
   - An expand icon opens the full Claude screen.
3. **Google tile** (largest), as divided rows with coloured line icons: next calendar event + time, Gmail unread + latest sender, recent Drive file, Authenticator. Then a create row: Doc, Sheet, Slides, Form. Tapping the header expands it.
4. **Microsoft** (half width) and **PC link** (half width), side by side:
   - **Microsoft:** Outlook unread count, next Teams meeting with Join, and "Word · Excel · OneDrive".
   - **PC link:** PC name, "● Online · [n] ms", and Clipboard / Send / Mirror icons.
5. **Favourites:** a row of 5 app icons.
6. **Universal search bar** "Search apps, Play Store, web", plus an all-apps button. Results come in sections:
   - installed apps;
   - if no installed app matches, a Play Store result with Install (opens `market://details?id=` or `market://search?q=`);
   - "Ask Claude about '…'";
   - video results (YouTube, Netflix, Prime Video, Crunchyroll deep links);
   - web suggestions (Google).
7. **Expanding is a transformation, not an app launch.** The tapped tile's bounds animate to full screen (about 550ms, ease cubic-bezier(.2,.9,.15,1)) while its preview cross-fades into the full view, and the other tiles fade and scale back to 0.94. Use Compose `SharedTransitionLayout` / `sharedBounds`. Back or a "Home" pill reverses it. The full views:
   - **Claude:** serif greeting, big composer, "Add folder / Opus 5.5 High / Auto" row, a create row (Docs, Slides, Design, Sheets, Data, Board), rows for Projects, Artifacts, Scheduled and Code sessions, and Recents with dates.
   - **Google:** search bar, Today, Inbox, create row, Authenticator code row, and an Apps grid where apps that aren't installed show "Get".
   - **PC link:** see section 3.
8. **Quick panel** (swipe down from the top of the home screen). Built from tiles, in the same look as home (tile surface, 22dp radii, line icons, divided rows, no pill-button grids), not Android's shade style:
   - Controls tile: Internet, Bluetooth, Flashlight, Do Not Disturb, Auto-rotate, Battery saver as line-icon rows or a compact icon row, plus the brightness slider. Where the system won't let an app toggle something directly, open its system panel instead.
   - Claude tile: "Ask Claude about this screen", Screenshot to Claude, Summarise notifications, Code task.
   - Launcher options row: home sections, theme.
   - Notifications tile, with a "Claude summary" at the top.
   - **Any tile can live here:** in edit mode, long-press a home or left-page tile → "Move to quick panel", or drag it to the top edge. Panel tiles can be reordered, resized, removed or moved back. The built-in panel tiles can be moved out or removed too.
   Also add real Quick Settings tiles through `TileService`: Ask Claude, Screenshot to Claude and Launcher options.
9. **Left page:** swipe right from home. Its own separate set of custom tiles (not shared with home), using the same tile types, sizes, editor and expand transformation. Empty state: "Add tiles" in edit mode. Home stays the start page; Back returns to it.
10. **Page 2:** all other apps grouped by category, with search.

Never show fake data. Use real data, a loading skeleton, or a clear empty state ("Connect Google to see your calendar").

## 3. Integrations (be honest about limits)

**Launcher basics**
- `MAIN` + `HOME` + `DEFAULT` intent filter.
- Apps via `PackageManager` / `LauncherApps`.
- Widget hosting via `AppWidgetHost`, so I can add real app widgets later.

**Google**
- Calendar: read through `CalendarContract` (READ_CALENDAR permission, no API key needed).
- Gmail unread and Drive recent files: Google sign-in through Credential Manager + `AuthorizationClient`, with read-only Gmail and Drive scopes. Tell me exactly which Google Cloud setup steps I need to click through.
- Create shortcuts open `docs.new`, `sheets.new`, `slides.new` and `forms.new`; Event opens the Calendar insert intent.
- Authenticator: an in-app TOTP viewer. Import accounts by scanning Google Authenticator's export QR (`otpauth-migration://`). Store secrets encrypted with an Android Keystore key, behind a biometric prompt. Never log them.

**Microsoft**
- Sign in with MSAL, then use Microsoft Graph for the unread count (`/me/mailFolders/inbox`) and the next meeting (`/me/calendarView` with `isOnlineMeeting`).
- Apps open through package intents.

**Video**
- No public APIs for Netflix, Prime Video or Crunchyroll, so search hands the query to each app via deep links or search intents.
- YouTube can use the Data API for results if I add a key; otherwise fall back to an intent.

**Claude**
- **Chat** uses the Anthropic API (Messages API with streaming, model `claude-opus-5-5`, effort selectable). My API key goes in on a settings screen and is stored encrypted, never committed. Also add an "Open in Claude app" action.
- **Projects:** claude.ai projects have no public API. Keep local "projects" (named chats with pinned files and instructions) and add "Open in Claude app". Tell me plainly what can't be synced.
- **Code:** sends the task to the PC companion, which runs Claude Code headless (`claude -p "<task>"`) in the chosen repo folder and streams the output back. Show the running sessions.
- **Notification summary:** a `NotificationListenerService` (with my permission) collects notifications, and Claude summarises them only when I ask.

**PC link** (Windows companion in `/companion`)
- **Pairing:** the PC shows a QR code holding a host address and a one-time key. After pairing, every request uses a token over TLS on the local network only. No cloud relay unless I ask.
- **Status:** CPU, GPU temperature (via `nvidia-smi` when present), RAM, storage, and ping.
- **Clipboard sync**, both directions.
- **Send files**, both directions (Android share target included).
- **Media controls:** play/pause, skip, volume.
- **Open on PC:** send the current link.
- **Notification mirroring** to Windows toasts.
- **Power:** lock, sleep, restart and shut down, each confirmed on the phone; plus Wake-on-LAN magic packets sent from the phone.
- **Mirror phone on PC:** the companion launches scrcpy over wireless ADB.
- **Control the PC:** open Moonlight if it's installed (with Sunshine on the PC); explain the setup in docs.
- **Claude Code runner** (see Code above).
- The companion runs in the system tray and auto-starts.

## 4. Phases (one PR each)

1. Repo, Gradle project, CI, launcher manifest, theme tokens, fonts, empty home screen. Debug APK as a CI artifact.
2. Home layout with all tiles in empty states, page 2 app drawer, universal search (apps + Play Store fallback + web + video handoff).
3. Expand transformation (shared bounds) for Claude, Google and PC link, plus the Claude tab pager with swipe.
4. Google: Calendar, Gmail, Drive, create shortcuts, Authenticator.
5. Claude chat over the API with streaming, settings screen, encrypted key storage.
6. PC companion v1: pairing, status, clipboard, files, power, Wake-on-LAN. Then the phone-side PC link screen.
7. Claude Code via the companion, notification mirroring, media controls, Open on PC, scrcpy/Moonlight.
8. Microsoft (MSAL + Graph).
9. Quick panel (reworked as tiles, any tile movable into it), left page with its own custom tiles, TileService tiles, Claude notification summary. Tiles get a location (home, left page, quick panel) so one editor moves them between all three.
10. Tab system (replaces the swipe navigation bar and my browser, see below).
11. Polish: animations at 120 Hz, haptics, accessibility (TalkBack labels, 48dp targets, contrast), battery check, release v1.0.

**Phase 10: tab system**
- Replace the normal swipe navigation with a tab bar at the bottom of the screen. The home menu (page 1, page 2, tiles, search) stays as it is.
- The bar uses the same UI as the mini Claude tab (`Frame` + `BarButton` in `ExpandedViews.kt`): same top bar, icons, colours and radii.
- The bar shows a **Home** button plus one tab per open app and open web page. Tap a tab to switch to it, Home to return to the home menu, and close a tab to drop it from the bar.
- **Replaces my browser:** register the launcher as the default browser (`ACTION_VIEW` on `http`/`https`, `BROWSABLE`), so links open as web tabs inside the launcher (`WebTab`), with address bar, back/forward and new tab. Web tiles and mini Claude share the same tab list.
- Stock-Android limits (no root), build the closest workable version and say so in the PR:
  - System gesture navigation can't be removed. Hide the navigation bar on launcher screens; over other apps, draw the tab bar with an `AccessibilityService` overlay (`TYPE_ACCESSIBILITY_OVERLAY`), with Home via `GLOBAL_ACTION_HOME`. Sideloaded apps need "Allow restricted settings" in App info before this can be turned on; explain it in `docs/setup.md`.
  - Other apps can't run inside the launcher. An app tab brings that app's task to the front; the list of open apps comes from `UsageStatsManager` (Usage access permission), since Android gives no recents API. Closing an app tab removes it from the bar only.

## 5. Rules

- Target Android 17 (API 37) with minSdk 31. Kotlin and Compose only, no XML layouts. Use Hilt for DI and DataStore for settings.
- Ask for each runtime permission only when its feature is first used, with a one-line reason.
- Keep secrets out of git. Use GitHub Actions secrets for signing, and on-device encrypted storage for user keys and tokens.
- Don't add paid services or new third-party accounts without asking me first.
- If something isn't possible on stock Android without root, say so in the PR and build the closest workable version.
- After each phase, tell me in one short message what to install and test on the phone.

Start with phase 1 now.
