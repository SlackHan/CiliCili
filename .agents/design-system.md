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

## Liquid Glass (`PrismGlassBackdrop.kt`, `PrismGlassOptics.kt`, `PrismGlassShaders.kt`, `PrismGlassSurfaces.kt`, `PrismGooGlassCanvas.kt`, `PrismOverlayHost.kt`)

- **Layered sibling backdrop capture** (zero recursive drawing):
  - Inner source (`NavHost` via `LocalLiquidGlassBackdrop`) feeds `PrismNavigationDock` and floating `SnackbarHost`.
  - Screen-local source (`PrismFloatingHeaderScaffold` via `LocalBarGlassBackdrop`) records each screen's scrolling body beneath its floating `PrismTopBar` and `bottomOverlay`, feeding live `PrismIconButton`, `PrismGlassButtonGroup` (unified `+` / `⋯` pill capsule), tinted `PrismFilledButton`, floating `PrismSearchField`, and the `+N 条新结果` pill with zero recursion — never mount a live `PrismGlassSurface` inside `NavHost` outside `LocalBarGlassBackdrop` (falling back to ancestor `LocalLiquidGlassBackdrop` causes `RenderNode` recursion).
  - Outer source (`NavHost + Dock` via `LocalOverlayGlassBackdrop`) records **only while an overlay is mounted** and feeds same-window `PrismOverlayHost` (`Sheet -> Alert -> Menu`).
  - `CloudflareVerifyDialog` stays in an isolated `Dialog` window because it embeds a sandboxed `WebView`.
- **Two-part Dock haze & lifted lens droplet:**
  - Compact centered `274.dp × 62.dp` capsule (`3 × 86.dp + 16.dp`, `21.dp` edge margin) with `normal.y^4` soft blurred top/bottom-only highlight (zero dark-mode outer ring).
  - Resting platter uses tone `4.0` (dark) / `90.0` (light) at `85%`, crossfading into `PrismLensGlass` drawn directly in `lensRect` coordinates (no `offset`/`size` clamping) with `1.0.dp` base blur + `15.6.dp` haze (`80%` dark / `74%` light) to balance sharp refraction with crisp Chinese glyph legibility.
- **Boolean toggle (`液态玻璃` On/Off, ultra-only) & performance discipline:**
  - **User setting** (Settings -> 外观 -> 液态玻璃): single boolean switch (`false` falls back to solid `SurfaceLevel.floatingOf`; `true` always renders full ultra-tier dual-stage haze, chromatic dispersion across all glass chrome/overlays, and clear `LensGlass` droplet thumbs on `PrismSwitch` / `PrismSegmentedControl` — no intermediate `标准` tier).
  - **Performance invariants**: downscale heavily blurred haze captures (`computeCaptureDivisor` + `adjustedDownscaledBlurPx`) and `Menu`/`Dialog`/`Goo` captures (`2x`), quantize animated layer sizes to `32px` steps (`quantizeLayerSize`) to stop Skia `RenderTarget` churn, cache `ComposeRenderEffect` wrappers (`CachedRenderEffect`) with reference-equality assignment guards, reuse `@Stable` scratch buffers (`GlassSurfaceScratch`, `GlassOpticsScratch`, `LensGlassScratch`, `ThumbLensScratch`) for zero per-frame allocations during scrolling, and short-circuit interior AGSL pixels (`innerLimit`) in `LIQUID_GLASS_LENS_AGSL` and `LIQUID_GLASS_GOO_AGSL`.
  - **API 33+ (Android 13-15)**: `RenderEffect.createBlurEffect` + saturation `ColorMatrix` + AGSL `RuntimeShader` (`uRefractionAmount`, `uDispersion`, `uContrast`).
  - **API 31-32 (Android 12)**: `RenderEffect.createBlurEffect` + `ColorMatrix` + FlClash rim optics (no sharp unblurred text re-drawn inside the lifted lens).
  - **API 26-30 (Android 8-11)**: High-opacity frosted tint fallback + directional optical rim.
- **Bar glass hygiene (zero dirty/wireframe pills):**
  - Never put `Modifier.shadow(...)` on translucent `BarButton`/`Pill`/`TintedPill` glass (bleeds muddy gray through light-mode fills); cast soft shadows strictly outside `outlinePath` via `EvenOdd` clip.
  - Keep `drawFlClashBarRim` contact stroke uniform and whisper-soft (`4.5%` light / `12%` dark) — never dark `16%` side brackets that read as `( )` outlines.
  - `PrismFloatingHeaderScaffold` fades the status bar and title line (`0.99 → 0.93 → 0.72 → 0`) for readable scrolling titles while `LocalBarGlassBackdrop` captures the raw unfaded body for live button refraction.
  - Keep `PrismGlassButtonGroup` compact (`2 × 35.dp` slots + `4.dp` horizontal padding = `78.dp × 40.dp`) and pair `+` with horizontal `CiliIcons.MoreHoriz` (`⋯`), never narrow vertical `⋮`.

## Motion Physics & Overlays (`PrismMotion.kt`, `PrismPopupMotion.kt`, `PrismOverlayHost.kt`, modular `Prism*.kt`)

- **`ContinuousSpring`:** Closed-form analytical damped harmonic oscillator (underdamped / critically damped / overdamped) stepped from a single `withFrameNanos` lockstep loop so velocity survives continuous pointer retargeting without clock resets.
- **Elastic Press (`PrismElasticPress.kt`):** Outward press swell (`1 + lift * min(1/4, maxGrowth / longestSide)`), rubber-band drag pull (`7/32` of shortest side), directional stretch (`0.5`), delayed full-lift (`>= 0.975`) on quick taps, and radial fingertip glow applied strictly in `graphicsLayer` across top-bar buttons, `PrismGlassButtonGroup`, `PrismFilledButton`, `PrismTonalButton`, and `PrismPillChip` (scroll-safe `pullEnabled = false` inside scrollable rows; never on list rows/cards).
- **Dock (`DockSprings`):** `Track`, `Press` (`k=311, ζ=0.593`), `Follow` (`k=1024, ζ=0.90`), `Lift` (`250ms`), `Travel` (`400ms, bounce=0.15`), `Jelly` (`k=100, ζ=0.40`, speed stretch / brake squash), `GlowIn`/`GlowOut`, plus `0.1s` fling slot projection.
- **Switch & Segmented (`PrismSwitch`, `PrismSegmentedControl`):** `51×31.dp` capsule switch with mid-crossing stretch, press swell, and `LensGlass` lifted thumb; `PrismSegmentedControl` runs FlClash velocity-driven jelly stretch (`k=162, c=7.6`, area-preserving `height / stretch^1.07`) with unclipped lifted `LensGlass` thumb and dual-layer label clipping.
- **Anchored Dropdown (`PrismDropdownMenu`):** Same-window `OverlayHost` rendered by `PrismGoo.pairResult` (direct port of FlClash `goo.dart` polynomial `smoothMin` + continuous-curvature squircles + adaptive ray-casting) and `PrismGooGlassCanvas` (1:1 root-pixel dual-pill `smoothMin` AGSL refraction via `LIQUID_GLASS_GOO_AGSL`, `regular -> menu` optics interpolation, `menuShadows` `29.dp` blur / `8.dp` Y-offset / `0.118f` scaled by `settled`/`remaining` strictly outside `platterPath`, and `LiquidGlassRim.menu` with root-aligned `LinearGradient` + `PorterDuff.Mode.ADD` drawn solely once merged and never during return). Opens `overAnchor` (`anchor.top - 8.dp`) via synchronized `PopupOpen` (`k=400, ζ=0.754`, `450ms`) driving both platter and droplet, `35ms`-delayed `PopupCorners` (`k=324, ζ=0.75`), uniform aspect-safe content scale clipped in root screen space, API 31+ `RenderEffect` content blur (`4.dp -> 0` + `1.9.dp` impulse), and full-button `GraphicsLayer` snapshot handoff; interrupts cleanly via `PopupClosingSnapshot` and returns via `PopupDroplet` (`k=165, ζ=0.80`, `500ms`).
- **Alert (`PrismAlertDialog`):** Same-window `34.dp` frosted glass card, `AlertEntry` (`235ms` critically damped `1.18 -> 1.0`), fade-only dismiss (`185ms`), elastic press/edge-pull (`4.dp` / `3.dp`), and press fade-to-40% (`50%` dark default) action buttons.
- **Floating Sheet (`PrismBottomSheet`):** Same-window `8.dp`-inset, `38.dp`-rounded floating card inside `ElevatedSurfaceScope` with `NestedScrollConnection` rubber-band overdrag (`100.dp`, `0.55`) and `0.099s` velocity-projected release.
- **Top-level tab transitions:** Symmetric `220ms` `easeInOut` crossfade (`PrismMotion.FadeTabDurationMs`).

## Iconography (`CiliIcons.kt` + `PrismGlyphBadge`)

- Cohesive `24×24` SF-Symbols-inspired vector set (`tanh`-lobe rounded gear, chamfered-seam isometric cube, fedora + sunglasses `Incognito`, dual-arrow `Sort`, tapered 3-bar `Filter`, concave 4-point `Sparkle`).
- **Two-tier settings icons:** `PrismGlyphBadge` renders a bare `21.dp` `onSurface` (`0.90f`) glyph inside a `24.dp` slot directly on the card background — zero extra colored or translucent backing plates (`insetStart = 52.dp` dividers).

## Corner Scale (`PrismShape.kt`)

`None(0)`, `Xs(4)`, `Sm(8)`, `Md(16)`, `Lg(20)`, `Xl(24)`, `ListGroup(26)`, `Xxl(28)`, `Alert(34)`, `Full(1000)` (floating sheet uses `SquircleShape(38.dp, 0.65f)`).
Dynamic containers use `PrismCorner.fit(shortestSide)` (≤ shortestSide / 3).

## Typography (`PrismTypography.kt`)

Clean sans-serif Dynamic Type scale; tabular numerals (`tnum`) for latency, counts, and sizes; `Monospace` reserved strictly for InfoHash, URLs, and raw JSON.

## Layout Safety & Copy Discipline

- **Less is More:** Omit self-explanatory subtitles, redundant capsules/plates, and duplicated labels. Use clean icon-only controls where icons communicate intent clearly (e.g., stealth toggle, card actions, bookmarks).
- **High-density search results:** Results render inside a continuous inset-grouped list (`26.dp` outer corners, `14%` inset dividers) with a compact 2-row layout (title + `site · size · ↑seeders` inline metadata with date fallback only when seeders are absent + 3 bare action icons with tinted fill reserved for bookmarked state); full InfoHash and date live in the tap-to-open sheet. Only the top search bar is pinned while the filter strip scrolls away; secondary filter input collapses into a filter icon button by default.
- **Progressive-disclosure settings:** Keep the root Settings screen compact with a lightweight search field (`SettingsSearchIndex`) and disclosure entries. Use hybrid disclosure inside categories: everyday 80/20 options appear first, lighter modules fold extras inline (`CollapsibleAdvancedSection`), and heavy modules (`DNS`, `Engine`) drill into 3rd-level advanced sub-pages (`settings/*/advanced`). Every settings sub-page exposes a top-bar `重置` pill (active strictly when `SettingsResetSpecs.modifiedCount > 0`) paired with inline `默认 X · 还原` chips on modified sliders/tunables. Sub-pages slide horizontally and automatically hide the floating bottom dock.
- **Floating dock clearance:** Every top-level scrollable screen adds `104.dp + navigationBars` bottom padding so the final item scrolls cleanly above the dock.
- **No layout shift on stealth toggle:** Only surface wash, placeholder/icon `Crossfade`, and compact pill badges transition.
- **Search scroll anchoring:** Never render `load_more_footer` while results are empty during loading. Buffer fast sites behind the skeleton up to `1.8s` (with subtle `StaggeredSiteChipArrival` chip pops) and lock row order on reveal with a single-clock staggered spring entrance (`8` visible rows, `520ms`, `34.dp` lift, `0.91 → 1.02 → 1.0` overshoot) so late duplicates enrich in place (`+1`) while new relevant items wait behind a floating `+N 条新结果` glass pill — never forcibly yank `scrollToItem(0)` during streaming arrivals.
- **Copy economy vs. affordance:** Trim redundant copy (no `(GB)` inside an input that already displays a unit chip, no duplicate `重置` buttons, no magnifying glass on numeric inputs). Never strip the sole cue for a hidden capability — replace hidden syntax (e.g., space-separated multi-term input) with self-evident controls (e.g., `+` chip builder) instead.
- **User-owned filters over pseudo-facets:** Do not pre-bake keyword-matching presets (e.g., `清晰度`/`规格` chips). Offer free-form `包含`/`排除` `+` term chips with long-press `常驻` / polarity-flip / `删除` persisted in DataStore, single-row `最小 – 最大` numeric inputs with independent `KB`/`MB`/`GB` dropdowns, and preset + custom date ranges (golden reference: `SearchFilterSheet.kt` + `SearchFilterSheetParts.kt`).
- **Actionable, data-backed controls only:** Hide failed/0-result sites from the filter strip (keep them sorted below hits in the diagnostics sheet, and always retain any actively selected site for deselection). Hide `做种` sort / `有做种` toggle when no current result reports `seeders`.
- **Unmistakable active filters & calm streaming:** Keep the funnel button and echoed chips solid `primary` blue whenever any filter (including pinned defaults) is active, and show explicit `已过滤 N 条结果` in filtered empty states. For fast multi-source streaming bursts (`<= 100ms`), never stack flashes, scales, bounces, and placement glides — prefer calm stability over flashy chaos.
- **Automated guardrails:** `DesignSystemLintTest` enforces zero legacy `Instrument*` references, explicit `bounds`/`PorterDuff.Mode.ADD` on `drawFlClashOverlayRim`, `PrismDropdownMenu` unmount/anchor-measure guards, no `load_more_footer` while search results are empty, shared `frameDeltaSec(...)` clamping, and centralized `resolveLiquidGlassTier` thresholds; `PrismLiquidGlassTier*Test`, `PrismDropdownAntiFlickerLintTest`, `Prism*ComposeTest`, `Node*ComposeTest`, and `ContinuousSpringTest` cover degradation tiers, oscillator velocity continuity, and interactive overlays; `ArchitectureGuardTest` enforces layering, `650`-line budget, zero unused explicit imports, and Android ICU-safe regexes.
