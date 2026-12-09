# Battery and performance audit (phase 10c)

Audit of everything that can wake the CPU, radio or sensors. Nothing uses WorkManager, AlarmManager, wake locks or location updates. Findings marked "fixed" were changed in this phase.

| Area | What it does | Cost | Fix / OK |
|---|---|---|---|
| StateFlows in `HomeViewModel`, `SearchViewModel`, `SurfaceViewModel.quick`, `PcExtrasViewModel` | `stateIn(WhileSubscribed(5_000))`; screens collect with `collectAsStateWithLifecycle` | Stops 5 s after the activity stops | OK |
| `stateIn(Eagerly)` (theme, tiles, shade/workspace layout, `ShellController`, `NotificationRepository`, `ClaudeEngine`, `AppRepository`, `BrowserSettings`, `NotificationSummarizer`) | Hold DataStore/secret/settings flows or callback-driven sources in app or view-model scope | No polling; recomputes only when the source emits | OK (needed so first frame has real data) |
| Weather tile | `getLastKnownLocation` (coarse) then one Open-Meteo request every 30 min, only while a Weather tile exists and home is collected | Negligible; no location updates registered | OK |
| Stocks tile | Quote request every 5 min while a Stocks tile exists and home is collected | Low | OK |
| Device tile | Reads the sticky battery intent every 3 s | Low | OK (only collected while the tile is on screen and home is started) |
| Google refresh | `HomeViewModel` looped `refresh()` every 10 min for the life of the process, even with the launcher in the background | A token + 2 API calls every 10 min while stopped | Fixed: the timer now lives inside the home data flow, so it stops with the activity |
| Microsoft refresh | On resume only, skipped when under a minute old | Low | OK |
| PC link polling | 10 s status/ping/capabilities only while home (or PC screen) is resumed; polling flag is turned off on pause | 3 small TLS requests per 10 s while visible | Fixed: backs off to 30 s while the PC is offline |
| Claude Code session polling | Session list every 4 s and a 20 s long-poll for output, both cancelled in `onPause`; output loop stops after 3 failures | Only while that screen is open | OK |
| Notification listener | Re-reads active notifications per post/remove; mirrors to the PC only when the user enabled it | Event driven | OK |
| Media session / calendar / app list / time ticks / quick settings | `callbackFlow` with `awaitClose` unregister, collected only while subscribed | Event driven | OK |
| Ad-block lists | Downloaded when the browser first needs them and when older than 4 days; no background job; a failure is not retried until the next process start | No wake-ups | OK |
| Screen capture | Foreground service (mediaProjection) grabs one frame, then `stopSelf()`; `onDestroy` stops the projection | Seconds, user-initiated | OK |
| WebViews (mini Claude, web tiles, browser tabs) | Pool of at most 6 live browser WebViews; least recently used background tabs are suspended; closed tabs and removed tiles are `destroy()`ed | RAM bounded | OK |
| WebView pausing | Pages kept running JS timers and media when the launcher was stopped or the view was off screen | Idle CPU and network | Fixed: `WebTabs.setPaused` calls `onPause` and `pauseTimers` when the launcher leaves the foreground, `onResume`/`resumeTimers` on return; a view is paused when it leaves a container and resumed when attached |
| Authenticator code ticker | 1 s tick for the countdown ring ran while composed, including with the activity stopped | Wake-up each second | Fixed: ticks only while the lifecycle is STARTED |
| Drag auto-scroll loops (`TileSurface`, `WorkspacePage`) | Frame-synced loop only while a tile is being dragged | None otherwise | OK |
| Network failures | Weather, stocks, Google, Microsoft, ad-block and Claude calls return an error state; none retry in a tight loop; Claude chat does not auto-retry | None | OK |
| Companion (Python) | No polling threads: FastAPI/uvicorn is event driven, `psutil.cpu_percent(interval=None)` is non-blocking, Claude Code event wait uses a `Condition` with timeout, tray tick runs only while the pairing window is open (auto-closes) | Idle CPU near zero | OK |

## Not verified

Measured battery drain needs a device and `adb shell dumpsys batterystats`; none of the above was profiled on hardware. The pause/resume change for WebViews was compiled and unit-reasoned but not exercised on a device.
