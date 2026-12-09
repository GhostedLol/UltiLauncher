# Design spec

The pixel reference is `docs/mockups/*.dc.html` (412×915 = Pixel 8 Pro in dp). Full brief: [build-prompt.md](build-prompt.md).

## Reading the mockups

- 1 CSS px = 1 dp; font px = sp.
- Inline `style` holds all layout. Flex/grid → `Row`/`Column`/`LazyVerticalGrid`; `gap` → `Arrangement.spacedBy`.
- `{{ name }}` holes come from `renderVals()` in each file's `<script type="text/x-dc">` (list data, icon paths on a 24×24 viewBox, colours).
- `<sc-for>` is a loop, `<sc-if>` a conditional, `<dc-import name="X">` embeds `X.dc.html`.
- `[Brackets]` mark live data; never ship them as text.
- The files load a `support.js` runtime that isn't in the repo; open the live view to see them rendered.

| File | Screen |
|---|---|
| `FinalHome.dc.html` | Home page 1: tile rects, expand transition, Claude tab/swipe logic |
| `FinalHomeProjects.dc.html`, `FinalHomeCode.dc.html` | Home with Projects / Code tab |
| `FinalClaude.dc.html` | Claude full view |
| `FinalGoogle.dc.html` | Google full view |
| `FinalPC.dc.html` | PC link full view |
| `FinalSearch.dc.html` | Search results |
| `FinalShade.dc.html` | Quick panel |

## Tokens

In code: `ui/theme/Color.kt`, `Shape.kt`, `Type.kt`.

| Token | Value |
|---|---|
| Background | `#1D1D1D` |
| Tile surface | `#252525` |
| Raised input | `#2B2B2B`, 1dp border `#383838` |
| Hairline divider | `#2E2E2E` |
| Text / muted | `#ECECEC` / `#9A9A9A` |
| Placeholder | `#8C8C8C` |
| Search pill | `#262626` |
| Accent / ink on accent | `#A78BFA` / `#1D1530` |
| Online | `#7FD3A8` |
| Icons | blue `#7AA2F7`, green `#6CC77A`, orange `#E8925B`, purple `#B39DF5`, red `#E57A7A`, pink `#E88AB8` |
| Fonts | Source Serif 4 (display), Inter (UI), downloadable Google Fonts |
| Radii | tiles 22dp, inputs 18–20dp, search pill round |

Look: dark, flat, calm. No tile outlines, pill-button grids, gradients or emoji. Line icons and text actions; only primary actions (Send, Join, Install) are filled.

## Home layout (page 1)

| Element | Top (dp) | Size |
|---|---|---|
| Grab handle | 6 | 40×4, `#3A3A3A` |
| Header | 22 | full width − 40, 64 tall |
| Claude tile | 96 | 380×192 |
| Google tile | 300 | 380×272 |
| Microsoft / PC link | 584 | 184×128 each, 12 apart |
| Favourites | 783 | 5 × 52dp, radius 15 |
| Search row | 847 | 52 tall, 16 side margins |

Expand transition: ~550ms, `cubic-bezier(.2,.9,.15,1)`; other tiles fade and scale to 0.94.

## Device adaptations

- **Status bar hidden** on the home screen: the header has its own clock and the top edge opens the quick panel. A swipe from the top edge still reveals the system bars and shade.
- **Camera cutout:** if the punch-hole sits over the grab handle, the handle moves just below the hole.
- **Gesture bar:** the search row keeps 16dp from the bottom, or the navigation-bar inset if larger.

## Behaviour not in the mockups

- **Left page (Workspace, phase 3.5):** swipe right from home. A separate set of custom tiles. Home stays the start page.
- **Quick panel (shade, phase 3.4):** tiles in the home look; any tile can be moved in or out in edit mode.
- **Page 2 (apps):** swipe left from home or tap the all-apps button. Grouped by the category each app declares; apps that declare none go under "Other".
- **Long-press any app** (drawer, favourites, search): add to / remove from favourites, App info, Uninstall.
- **Favourites:** first run picks your default phone, messages, browser and camera apps plus Google Photos. Empty slots open page 2.
- **Search sections:** installed apps; Play Store (only when nothing installed matches); Ask Claude; Watch (installed video apps, YouTube web otherwise); Web (Google suggestions).

## Visual check

`app/src/test/.../HomeScreenshotTest` renders home, the app drawer and search at 412×915 on the JVM, with test-only sample apps. Record with:

```bash
./gradlew testDebugUnitTest -Proborazzi.test.record=true
```

The image lands in `app/src/test/screenshots/` (system fonts stand in for Inter/Source Serif 4 there).
