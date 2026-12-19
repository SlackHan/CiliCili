# CiliCili Prism Design System

Adopted from FlClash (`prism_ui`, `.agents/surfaces.md`, `.agents/ios-measurements.md`), adapted natively to Jetpack Compose for Android.

## Core Principles

- **Fills draw structure; color marks state.** Surfaces separate by lightness step (`SurfaceLevel`), never by structural `1.dp` borders.
- **Keep neutrals calm.** Surface chroma stays near zero in `VIVID`/`SOFT`/`MONOCHROME` modes, and gently tinted in `TINTED` mode.
- **Independent status colors.** Success (green), warning (orange), and error/destructive (red) never harmonize with the user's seed hue.
- **Continuous curvature everywhere.** Use `PrismShape` / `SquircleShape` tokens scaled by shortest side (`PrismCorner`).
- **Spring motion.** Prefer damped physical springs (`spring(...)`) for toggles, segmented thumbs, and floating dock platters.

## Surface Ladder (`PrismSurface.kt`)

| Level | Light Tone | Dark Tone | Purpose |
| --- | --- | --- | --- |
| `Page` | 94 (`surfaceContainer`) | 6 (`surface`, `#000000` in OLED) | Scaffold body, sheets |
| `Card` | 98.5 (`surfaceBright`) | 15 (`surfaceContainer`) | Cards, grouped sections |
| `Block` | 94 (`surfaceContainer`) | 21 (`surfaceContainerHigh`) | Segmented track, chips, inputs inside a card |
| `Inset` | 89.5 (`surfaceContainerHighest`) | 27 (`surfaceContainerHighest`) | Slider tracks, inactive switch tracks, subtle wells |

- `PrismCard` automatically reads `LocalSurfaceLevel.current.next` and provides that level to descendants via `SurfaceScope`.
- Dark-mode bottom sheets wrap content in `ElevatedSurfaceScope`, lifting every level by one tier.
- Scrolling list cards omit drop shadows for smooth 120 Hz frames; hero/overview cards and floating chrome carry soft shadows.

## Color Styles (`PrismColor.kt`)

| Style | Accent | Surfaces |
| --- | --- | --- |
| `VIVID` | Seed hue preserved (light tone 35-60, dark +3 in 50-75) | Near-gray |
| `TINTED` | Same as `VIVID` | Subtle seed wash (chroma capped) |
| `SOFT` | Muted lower-chroma seed | Near-gray |
| `MONOCHROME` | Ink black / bright white | Pure neutral gray |

## Liquid Glass (`PrismLiquidGlass.kt`)

- Uses a **sibling backdrop capture layer** (`NavHost` wrapped in `liquidGlassBackdropSource`, consumed by sibling `PrismNavigationDock` and floating `SnackbarHost`) to guarantee zero recursive drawing.
- **API 33+ (Android 13+)**: `RenderEffect.createBlurEffect` + saturation/brightness `ColorMatrix` + AGSL `RuntimeShader` edge refraction & dispersion + optical specular rim.
- **API 31-32 (Android 12)**: `RenderEffect.createBlurEffect` + `ColorMatrix` + specular rim.
- **API 26-30 (Android 8-11)**: High-translucency frosted tint + vertical sheen + specular rim.
- Toggled via Settings → 外观与主题 → 液态玻璃; falls back cleanly to solid `SurfaceLevel.floatingOf` when disabled.

## Corner Scale (`PrismShape.kt`)

`None(0)`, `Xs(4)`, `Sm(8)`, `Md(16)`, `Lg(20)`, `Xl(24)`, `ListGroup(26)`, `Xxl(28)`, `Alert(34)`, `Full(1000)`.
Dynamic containers use `PrismCorner.fit(shortestSide)` (≤ shortestSide / 3).

## Typography (`PrismTypography.kt`)

Clean sans-serif Dynamic Type scale; tabular numerals (`tnum`) for latency, counts, and sizes; `Monospace` reserved strictly for InfoHash, URLs, and raw JSON.

## Layout Safety & Copy Discipline

- **Less is More:** Omit self-explanatory subtitles, tutorials, and redundant labels. Use clean icon-only controls where icons communicate intent clearly (e.g., stealth toggle, card actions, bookmarks).
- **High-density search results:** Results render inside a continuous inset-grouped list (`26.dp` outer corners, `14%` inset dividers) with a compact 2-row layout (title + inline metadata + 3 compact action icons); full InfoHash lives in the tap-to-open sheet. Only the top search bar is pinned while the filter strip scrolls away; secondary filter input collapses into a filter icon button by default.
- **Two-level settings:** Keep the root Settings screen to one compact viewport (`外观` / `DNS` / `检索` disclosure rows + `隐私` + `关于`). Sub-pages use horizontal slide transitions and automatically hide the floating bottom dock.
- **Floating dock clearance:** Every top-level scrollable screen adds `104.dp + navigationBars` bottom padding so the final item scrolls cleanly above the dock.
- **No layout shift on stealth toggle:** Only surface wash, placeholder/icon `Crossfade`, and compact pill badges transition.
- **Search scroll anchoring:** Never render `load_more_footer` while results are empty during loading. Pin to index 0 during streaming arrivals until the user manually scrolls down.
- **Automated guardrail:** `DesignSystemLintTest` enforces zero references to legacy `Instrument*` components.
