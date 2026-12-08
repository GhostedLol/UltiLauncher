# Phase plan

Original phases 1–10 are in [build-prompt.md](build-prompt.md). Phases 1–3 are done. This plan adds the shell rework (tabs, own browser, shade, workspace) and slots it in.

## English summary

The launcher stops using Android's swipe/recents system. A bottom tab bar (same look as the Claude tab) shows open apps and a Home button, and it replaces Android's navigation bar and the phone's browser. The launcher runs its own app manager and its own browser (same engine as mini Claude) with an ad blocker, a password manager and Chrome's cookies. The swipe-down shade becomes a tile surface you can rearrange, and a left page holds a separate set of tiles you can minimise, move and resize like windows on a PC, snapping to a grid. Notification and message tiles get swipe-to-dismiss, can optionally grow to fit new items, and when they're too small they swap their app shortcuts for the latest messages after you look at them for a moment.

## Order

| Phase | Name | Depends on |
|---|---|---|
| 3.1 | Quick fixes (do first) | none |
| 3.2 | Shell: tab bar and app manager | 3.1 |
| 3.3 | Own browser | 3.2 |
| 3.4 | Shade rework | 3.2 |
| 3.5 | Workspace page (left) | 3.2, 3.4 |
| 3.6 | Notification and message tiles | 3.4 |
| 4–10 | Original plan, unchanged | 5 needs 3.1 |

Phases 3.2–3.6 each get one PR. They land before phase 4 so every later feature (Google, Claude chat, PC link) is built on the new shell once.

## 3.1 Quick fixes

- Claude send: the mini Claude tab loads `claude.ai/new?q=…`, which claude.ai ignores, so it just opens the home page. Interim fix: load `claude.ai/new`, wait for the page, then fill the composer and submit with injected JS (fall back to copying the text to the clipboard with a toast). Final fix is phase 5 (API chat).
- Favourites spacer: reserve a fixed gap above the favourites row. Tiles scroll inside the area above it, never under it.
- Favourites toggle: setting "Show favourites". Also hide the row (and its spacer) when no favourites are set; empty-slot placeholders only show while editing.
- Notifications tab: hide it when there are no notifications, show it again when one arrives.
- Device tab: fix the misplaced bar (align to the tile grid and the other tiles' bars). Add power draw (W, from battery current × voltage), charge rate (W while charging, plus time to full), and charger type. Show the charging amount more prominently when it is larger than a set threshold.

## 3.2 Shell: tab bar and app manager

- Remove the normal swipe/gesture navigation use: the launcher hides the system bar and draws its own bottom tab bar.
- Bar contents: Home button (fixed, left) then one tab per open app or browser tab. Tapping switches, X or swipe-up closes, long-press reorders.
- Same UI as the Claude tabs: text/icon tabs with the 2dp purple underline on the active one.
- Own app manager: tracks open apps itself (not Android recents). Each entry stores package, task id, last-used time and a thumbnail. Apps that Android lets us embed or reopen come back to the same task; others relaunch. Be honest in the PR about what stock Android allows without root (an app's own window can't be hosted inside the launcher, so switching is a task bring-to-front).
- Needs `QUERY_ALL_PACKAGES` (already used), usage access for open-app detection, and an accessibility or foreground-service helper only if required. Ask each permission on first use.
- Mini Claude and the browser are tabs in the same bar.
- The bar auto-hides on the Home page's search row so the search keeps its spacing.

## 3.3 Own browser

- Replaces the phone's browser. Registers as a browser (`BROWSABLE` + `http/https` intent filters) so it can be the default.
- Same engine as mini Claude (Android WebView), shared by all tabs.
- Features, each toggleable in settings:
  - Ad blocker: filter lists (EasyList-style) matched in `shouldInterceptRequest`, plus cosmetic hiding by injected CSS. Lists update on a schedule.
  - Password manager: Android Credential Manager / Autofill service, stored in an encrypted Keystore-backed store behind biometrics. Import from Chrome CSV export.
  - Cookies from Chrome: Chrome on Android doesn't expose its cookie jar to other apps. Plan: sign in with Google through Credential Manager and sync via a Chrome-compatible import file, or import the cookie export; be explicit in the PR that live sync from Chrome isn't possible without root.
  - Chrome-style features: tab strip (via the shell), omnibox with search suggestions, bookmarks, history, find in page, desktop site, downloads, incognito, popup blocking.
- Universal search opens results in this browser.

## 3.4 Shade rework

- Restyle to match the rest of the launcher (flat, `#252525` tiles, 22dp radii, purple accent).
- Everything in the shade is a tile: toggles, brightness, Claude bar, notifications (with the "Claude summary"), launcher options.
- Edit mode: long-press a tile to drag it in, out and around. Home-screen tiles can be moved into the shade and back; they keep their settings.
- Same tile engine and grid as the home page, so one tile model is used everywhere.

## 3.5 Workspace page (left of Home)

- A separate set of custom tiles, with its own add/remove list.
- Tiles behave like windows on a PC:
  - Minimise to a small chip row and restore.
  - Move by dragging; they snap to the grid on release.
  - Resize between fixed sizes (for example 1×1, 2×1, 2×2, full width); also snaps.
  - Opening one tile can open related tiles (for example Calendar opens Mail and Meet).
- Layout is saved per tile and survives restarts.

## 3.6 Notification and message tiles

Applies to the Notifications and Messages tiles wherever they sit (Home, Shade, Workspace), using the one tile model from 3.4.

- Swipe to dismiss: swipe a notification row left or right to clear it (cancels it through `NotificationListenerService`, same as the existing X button). Row slides out, the rest close the gap; a short "Undo" snackbar restores it in the tile (Android can't re-post another app's notification, so undo only keeps it visible in the launcher). Rows of ongoing/non-clearable notifications don't swipe.
- Setting "Auto-expand tiles" (off by default, per tile with a global default):
  - On: when the tile has more items than fit, it grows to the next allowed size (Small → Wide → Medium → Large, within its `sizes` list) and shrinks back when items are cleared. Neighbouring tiles reflow with the grid animation; never larger than the user's max size for that tile.
  - Off: the tile keeps its size. If it's too small to show items (Small Messages shows the app-shortcut row, Small Notifications shows only icons), it uses "glance to peek" below.
- Glance to peek (only when auto-expand is off and the tile is too small):
  - Trigger: the tile is fully on screen with unread items, the page is idle (no touch or scroll) and you look at it for about 1.5s (setting: 1–3s). Then it cross-fades from the app shortcuts to the latest messages/notifications (one or two lines, sender + text).
  - It returns to shortcuts after ~5s, when you scroll away, or on touch outside it. Tapping while peeking opens that message; the shortcuts come back for the next tap.
  - Look detection: optional "Use front camera" setting, with ML Kit face detection on-device (face present + eyes open, low frame rate, only while Home is visible, nothing stored or sent). Android can tell you're looking at the phone, not at one tile, so with several small tiles it peeks the one with the newest unread item. Camera permission asked on first enable. Without the camera, the idle timer alone is the trigger.
- Animations use the shared animation spec; peek uses a 300ms cross-fade, expand uses the grid reflow.

## Optimise and unify (suggestions)

| Idea | Why |
|---|---|
| One tile model and renderer for Home, Shade and Workspace | Move tiles anywhere with no duplicate code |
| One settings and options screen with search | All toggles in one place; nothing hidden in sheets |
| One grid and snapping engine | Same behaviour for home, shade and workspace |
| One shared WebView pool | Mini Claude, browser and web tiles share cookies and memory; restore tabs after process death |
| Tab/session persistence | Reopen where you left off after a reboot or kill |
| Suspend background tabs | Saves battery and RAM; thumbnails stand in |
| One notification pipeline | Tab badges, shade list and Claude summary share one source |
| Backup and restore of layout and settings (export file) | Safe to reinstall; move between phones |
| Gestures kept optional | Back button and swipe-up close still work for accessibility |
| One animation spec file (durations, easing) | The 550ms shared-bounds feel everywhere |
| Screenshot tests for the tab bar, shade and workspace | Catches layout drift in CI |
| Safe mode / "reset to Pixel Launcher" shortcut | Recovery if the shell breaks while it replaces system navigation |
