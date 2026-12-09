# Phase plan

Original phases 1–10 are in [build-prompt.md](build-prompt.md). Phases 1–10 and 3.1–3.6 are done. 3.7–3.13 are in progress for v1.1; see the status table below.

## English summary

The launcher stops using Android's swipe/recents system. A bottom tab bar (same look as the Claude tab) shows open apps and a Home button, and it replaces Android's navigation bar and the phone's browser. The launcher runs its own app manager and its own browser (same engine as mini Claude) with an ad blocker, a password manager and Chrome's cookies. The swipe-down shade becomes a tile surface you can rearrange, and a left page holds a separate set of tiles you can minimise, move and resize like windows on a PC, snapping to a grid. Notification and message tiles get swipe-to-dismiss, can optionally grow to fit new items, and when they're too small they swap their app shortcuts for the latest messages after you look at them for a moment.

v1.1 additions (3.7–3.12): the look moves from window-style chrome to the Claude desktop/mobile app's style. Messages, Video, Google and Microsoft tiles get shortcuts you pick, and a large Messages tile shows your favourite apps beside a scrollable list of recent messages. Now Playing gets a full-screen player. In edit mode you drag a tile to move it and drag its edges to resize it, everywhere. The left page becomes a desktop where tiles and real apps open as windows you can enlarge. The tab bar and the swipe-down shade work over every app, not just the launcher.

## Status of 3.7–3.13

| Phase | Done | Still to do |
|---|---|---|
| 3.7 Claude restyle | Claude theme and serif type; all dropdown menus are bottom sheets | Workspace title strips, composer and list-row restyle, grouped settings screens, left rail |
| 3.8 Shortcuts | Messages app picker; Video and Microsoft shortcut pickers (cog) | Google row and create-shortcut pickers; large Messages tile with scrollable list |
| 3.9 Full player | Full player: artwork, seek, controls, app actions, queue, volume, output picker, tinted background | Entry from the tab bar while audio plays |
| 3.10 Drag and resize | Drag to move, edge handles to any size, TalkBack move and resize actions | Live haptic ticks while resizing |
| 3.11 Desktop windows | "Open in a window" app action (freeform launch with Shizuku) | Enlarge/restore, snap, taskbar tabs, pinned desktop shortcuts |
| 3.12 System-wide shell | Tab bar and swipe-down shade over every app, status row, two-stop shade, fullscreen hiding | Swipe-up on the bar to close all |
| 3.13 Shizuku task tabs | Exact switching, real close, sync with recents | One tab per task, thumbnails, freeform launch, "Pin as tab" app action | Rename/icon for pinned tabs |

## Order

| Phase | Name | Depends on |
|---|---|---|
| 3.1 | Quick fixes (do first) | none |
| 3.2 | Shell: tab bar and app manager | 3.1 |
| 3.3 | Own browser | 3.2 |
| 3.4 | Shade rework | 3.2 |
| 3.5 | Workspace page (left) | 3.2, 3.4 |
| 3.6 | Notification and message tiles | 3.4 |
| 4–10 | Original plan (done) | 5 needs 3.1 |
| 3.7 | Claude app restyle | 10 |
| 3.8 | Configurable tile shortcuts, split Messages tile | 3.6, 3.7 |
| 3.9 | Now Playing full player | 3.7 |
| 3.10 | Drag to move and edge-drag resize | 3.7 |
| 3.11 | Desktop workspace with app windows | 3.10 |
| 3.12 | System-wide tab bar and shade | 3.2, 3.4 |
| 3.13 | Shizuku: real task tabs | 3.12 |

Each phase gets one PR. 3.7 goes first among the new phases so the later ones are built in the new look once. 3.12 is independent and can run in parallel.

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

## 3.7 Claude app restyle

Replace the window-style (desktop OS) chrome with the patterns of the Claude desktop and mobile apps.

- Remove the workspace title strips (dark bar with minimise / resize / dots). Windows become plain rounded cards; their actions move to a long-press or "…" menu shown as a bottom sheet, like the Claude mobile app's menus.
- All `DropdownMenu`s become Claude-style bottom sheets (grab handle, grouped rows, line icons, muted secondary text).
- Palette: Claude's warm-grey dark mode as a theme alongside the current neutral one. Sample exact values from the Claude app on the phone; don't guess hex codes. Keep the purple accent, and add Claude's clay accent as an option.
- Type: serif display for greetings and big headings, sans for UI, as the Claude app does. Sentence-case labels, no all-caps.
- Components: Claude-style composer everywhere (rounded raised box, "+" left, model pill and round send right); suggestion chips under empty states; list rows with a title and a muted date like Claude's Recents.
- Settings and Options: grouped list screens like Claude mobile settings (section headers, chevron rows, switches on the right).
- Shade and Workspace use a left-rail feel where there's room (icon + label list like the Claude sidebar) instead of a window row.
- Update `design-spec.md` tokens and the screenshot tests in the same PR.

## 3.8 Configurable tile shortcuts, split Messages tile

One shared "Shortcuts" setting (the AppFolder picker: pick, reorder, remove, any installed app) used by Messages, Video, Google and Microsoft.

- Messages:
  - Shortcuts are only your favourited messaging apps (default: the current auto list, so nothing changes until you edit it).
  - Small: shortcut row only (3.6 glance-to-peek still applies).
  - Wide and up: shortcuts in a column on the left, recent messages on the right (sender, text, time; grouped per conversation).
  - The message list scrolls inside the tile. Nested scroll: the list scrolls first, then hands off to the page at its top or bottom edge. Tap opens the conversation; swipe dismisses (3.6).
- Video: pick and order the apps shown (default: the current auto list with ReVanced preferred).
- Google: pick which rows show (Calendar, Gmail, Drive, Authenticator) and which create shortcuts show (Doc, Sheet, Slides, Form, plus Event, Meet, Keep or any app).
- Microsoft: pick from Outlook, Teams, Word, Excel, PowerPoint, OneDrive, OneNote, or any app.
- Settings live in the tile's settings sheet and the one Options screen.

## 3.9 Now Playing full player

- Expand icon on the Now Playing tile, using the same 550ms shared-bounds transformation as Claude and Google.
- Full view: large artwork, title and artist, seek bar with position (`MediaController` position + `seekTo`), play/pause, previous/next, shuffle and repeat when the app exposes them, queue when the app exposes it, volume, output device (opens the system output switcher), "Open app".
- Background tinted from the artwork (Palette), kept dark and flat.
- Also reachable from the shade and from the tab bar while audio plays.
- Limit: lyrics and app-specific actions only show if the app publishes them as custom actions.

## 3.10 Drag to move and edge-drag resize

Applies to Home, Shade and Workspace through the one surface engine.

- Edit mode: drag a tile's body to move it; drag any edge or corner handle to resize it.
- Size snaps to whole grid cells live while dragging, with haptic ticks. Any width×height between the tile type's minimum and maximum, not only the preset list. Tile content picks its layout from size breakpoints.
- Home and Shade: neighbours reflow with the grid animation. Workspace: free placement, snapped, overlap allowed (front-most wins).
- Accessibility: TalkBack custom actions "Wider", "Narrower", "Taller", "Shorter", "Move up/down/left/right".
- Replaces the current resize button and size list.

## 3.11 Desktop workspace with app windows

The left page becomes a desktop.

- Windows: tiles and real apps open as windows. Enlarge (fill the page), restore, minimise to the tab bar, snap to left/right half or a quarter, close.
- The shell tab bar is the taskbar for this page: one tab per window, active one underlined.
- Desktop background with pinned app and tile shortcuts; long-press for the bottom-sheet menu (3.7).
- Real apps: launched with `ActivityOptions.setLaunchBounds()` into a freeform window placed over the desktop at the window's size.
- Limits (state in the PR):
  - Needs freeform windows on the phone (Developer options, "Enable freeform windows", or the desktop windowing mode where the Android build has it). Test on the Pixel 8 Pro; if it's not available, apps open full screen as a tab instead.
  - A launcher can't draw another app inside its own UI on stock Android. App windows are system windows: the launcher sets their first position and size; moving and resizing after that uses the system's window controls.
- Layout and open windows are saved and restored after a restart.

## 3.12 System-wide tab bar and shade

Make the launcher's tab bar and shade the ones you use in every app.

- Tab bar: the accessibility overlay (from 3.2) becomes the main mode once enabled: the bar draws over every app, switching brings the task to front, and Android recents is never needed. Swipe-up on the bar or a tab closes it.
- Shade: the overlay catches a swipe down from the top edge over any app and opens the launcher shade (same tiles as 3.4). Notifications come from the existing listener; toggles that apps can't flip open the system panel, as now.
- Limits (state in the PR):
  - The system gesture handle and system shade can't be removed on stock Android without root. Our bar sits above the handle; the system shade stays reachable with a second swipe.
  - Needs the accessibility service on (asked on first use, with a one-line reason). Keep "Safe mode" to turn the overlay off.
- The bar sits at the top, just under the status bar, in the launcher and over other apps (done early, see CHANGELOG). At the top it never covers the keyboard or an app's bottom navigation.
- Optional Shizuku support: see 3.13.

## 3.13 Shizuku: real task tabs

First part done (Launcher options row, task ids, exact switching, real close, sync with recents). Still to do: one tab per task for apps with several windows, thumbnails, front app from Shizuku, freeform launch, custom pinned tabs, and the on-device tests below.

[Shizuku](https://shizuku.rikka.app/) lets an app call system APIs with ADB (shell) rights, without root. Optional: everything keeps working without it.

- Setup: install Shizuku (free, open source), start it once per reboot with Wireless debugging (needs Wi-Fi), grant the launcher access. Launcher options shows the status and a "Start Shizuku" link.
- With Shizuku on:
  - Tabs are real tasks: two windows of one app are two tabs, switching moves that exact task to the front instead of relaunching.
  - Close ends the task (like swiping it away in recents).
  - Live thumbnails from task snapshots for the tab long-press preview and the workspace.
  - Exact front-app tracking from the task list, so the bar no longer depends on accessibility events (fixes glitches from missed or noisy events).
  - Open apps as freeform windows at a given size for 3.11 (`am start --windowingMode`), if the Android build supports freeform.
  - Custom tabs: pin an app, an app shortcut (a chat, a playlist) or a deep link as a permanent tab with your own name and icon; it opens or reuses its task.
- Test on the phone (not knowable from docs): hiding the system gesture handle, blocking the system shade while ours is on (`cmd statusbar`), each via shell commands; ship only what works.
- Still not possible: drawing another app inside the launcher (needs a system-signed app), and Shizuku stops on reboot until restarted.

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
