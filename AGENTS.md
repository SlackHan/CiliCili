# CiliCili Agent Guide

This file is automatically loaded by coding agents (both local and Remote Agents). Follow these conventions whenever making changes in this repository.

## Project Overview

**CiliCili** is an Android multi-source magnet & BT search application built with **Kotlin + Jetpack Compose** (minSdk 26, compileSdk/targetSdk 35, JVM 17), paired with a Python rule-sync & health-probe pipeline for daily public indexer subscriptions.

## Repository Layout

- `app/src/main/java/com/lanhan/cilicili/`
  - `data/` — Room database (`SiteRuleEntity`, `BookmarkEntity`, `SearchHistoryEntity`), DataStore settings, OkHttp & WebView `cf_clearance` session persistence.
  - `domain/` — Multi-protocol parsers (`HTML` XPath/CSS, `JSON_API`, `RSS`/Atom, `PROWLARR`, `TORZNAB`), `SearchOrchestrator`, relevance filtering, `SiteHealthChecker`, `AppUpdateChecker`.
  - `ui/prism/` — Prism / FlClash design system (`PrismColor`, `PrismSurface`, `PrismShape`, `PrismLiquidGlass`, `PrismTypography`, `PrismMotion`, `PrismGoo`, `PrismOverlayHost`, `PrismComponents`).
  - `ui/{search,sites,settings,components}/` — Compose screens, ViewModels, dialogs, Cloudflare verification dialog.
- `app/src/main/assets/sites_default.json` — Bundled default site rules seeded into Room on first launch.
- `app/src/test/` — Kotlin JUnit tests (parsers, relevance filter, color engine, `ContinuousSpringTest`, `PrismPopupMotionTest`, repository logic, `ArchitectureGuardTest`, `DesignSystemLintTest`).
- `scripts/` — `sync_rules.py` compatibility facade over `scripts/rule_sync/` (domain discovery, Prowlarr public Cardigann YAML conversion, live probing), `domain_sources.json`, `test_sync_rules.py`.
- `rules/` — CI-generated subscription output (`sites_live.json`) and daily probe report (`sync_report.md`).
- `.agents/design-system.md` — Authoritative UI/UX design specification.
- `.github/workflows/` — `sync-rules.yml` (daily rule sync to `main`) and `release.yml` (tag `v*` APK build & GitHub Release).

## Build & Verification Commands

Run the relevant checks before opening a PR:

- **Android unit tests (Linux/macOS/Remote Agent):**
  ```bash
  CI=true bash ./gradlew testDebugUnitTest --no-daemon
  ```
- **Android unit tests & Debug APK (Windows):**
  ```powershell
  .\gradlew.bat testDebugUnitTest assembleDebug
  ```
- **Python rule-sync unit tests:**
  ```bash
  python3 -m unittest discover -s scripts -p "test_*.py"
  ```

Notes:
- `CI=true` skips Aliyun Maven mirrors in `settings.gradle.kts` and resolves directly from Google Maven / Maven Central (recommended in overseas cloud environments).
- `gradlew` may not have the executable bit set on Linux checkouts; invoke via `bash ./gradlew` or ensure `+x`.
- Target bytecode is JVM 17 (`sourceCompatibility` / `targetCompatibility` / `jvmTarget = 17`).

### Local Emulator Deployment (MuMu `#0` & `#2`)

When asked to build, install, or verify on a local MuMu Android emulator:

- Use `adb` from `PATH` (aligned with `sdk.dir` in `local.properties`) and always pass `-s <serial>` explicitly to avoid installing to the wrong emulator or physical device.
  - **MuMu `#0`** (`127.0.0.1:16384`, Android 12 / API 32): fallback tier verification (`RenderEffect` blur + `ColorMatrix`, no AGSL `RuntimeShader`).
  - **MuMu `#2`** (`127.0.0.1:16448`, Android 15 / API 35): primary Liquid Glass verification (`RuntimeShader` SDF refraction, dispersion, and `uContrast` softening).
- If `adb devices` does not list the target serial, run `adb connect <serial>` first.
- Standard deploy & launch steps (run the Windows build command above first whenever source code changed; skip straight to install/launch if verifying an already-built APK):
  1. **Install Debug APK:**
     ```powershell
     adb -s 127.0.0.1:16448 install -r app\build\outputs\apk\debug\app-debug.apk
     ```
  2. **Cold-restart & launch main activity (`com.lanhan.cilicili/.MainActivity`):**
     ```powershell
     adb -s 127.0.0.1:16448 shell am start -S -n com.lanhan.cilicili/.MainActivity
     ```

### Debug vs. Release Signing

- `assembleDebug` signs with the `Android Debug` key; `assembleRelease` signs with the fixed release certificate (`CN=CiliCili`, configured via environment variables or ignored `local.properties`). Because signatures differ, do not overwrite one with the other via `adb install -r`.
- Use `assembleDebug` for daily deployment to MuMu `#0`. To verify R8 shrinking and release signing locally, run `.\gradlew.bat assembleRelease` and inspect with `apksigner verify` instead of installing over the emulator's Debug build.

## UI & Design System Rules

- **Mandatory reference:** Before editing anything under `app/src/main/java/com/lanhan/cilicili/ui/`, read `.agents/design-system.md` and follow every rule strictly.
- **Core visual invariants:**
  - Four-tier borderless surface ladder (`Page → Card → Block → Inset` via `SurfaceScope`); no structural `1.dp` borders.
  - Four seed color styles (`VIVID`, `TINTED`, `SOFT`, `MONOCHROME`) plus optional OLED pure black, and slate-indigo `stealth*` semantic tokens for stealth mode.
  - Use `PrismShape` / `SquircleShape` and spring motion.
  - Liquid Glass uses dual sibling backdrop capture (`NavHost` -> `PrismNavigationDock` / `SnackbarHost`; outer `NavHost + Dock` -> same-window `PrismOverlayHost` active strictly when a `Sheet` / `Alert` / `Menu` is mounted) with API 33+ AGSL refraction/dispersion/`uContrast`, API 31-32 `RenderEffect` blur, and API 26-30 frosted fallback.
  - Lockstep analytical spring motion (`PrismMotion.kt`, `ContinuousSpring`, `DockSprings`, `OverlaySprings`): preserve velocity across pointer retargeting; `PrismDropdownMenu` morphs bidirectionally out of/back into `prismPopupAnchor`, `PrismAlertDialog` enters `1.18 -> 1.0` and dismisses fade-only with press fade-to-40% buttons, and `PrismBottomSheet` floats (`8.dp` inset, `38.dp` corners) with rubber-band drag release.
  - Top-level scrollable screens must include `104.dp + navigationBars` bottom clearance for the floating dock.
  - **Motion discipline:** Interactive state switches (such as stealth mode toggle) must never cause vertical layout shift; prefer color transitions, `Crossfade`, and compact in-place pill badges.
- **Icons & launcher icon:**
  - Use `CiliIcons` cohesive SF-style `24×24` vector icons across business UI, and `PrismGlyphBadge` pure **two-tier inverted** icons (`24.dp` slot, `21.dp` `onSurface` glyph directly on the card surface with zero extra background plate) as settings item prefixes.
  - The launcher icon follows a minimal black / white / orange geometric design; when modifying it, keep `app/src/main/res/values/colors.xml`, `app/src/main/res/values-night/colors.xml`, and `app/src/main/res/drawable/ic_launcher_monochrome.xml` in sync.
- **Automated guardrails:** `DesignSystemLintTest` enforces zero legacy `Instrument*` references, explicit `bounds`/`PorterDuff.Mode.ADD` on `drawFlClashOverlayRim`, `PrismDropdownMenu` unmount/anchor-measure guards, no `load_more_footer` while search results are empty, and shared `frameDeltaSec(...)` clamping; `ArchitectureGuardTest` enforces layering, `650`-line budget, zero unused explicit imports, and Android ICU-safe regexes.

## Site Rules & Subscription Pipeline Conventions

- **Do NOT hand-edit `rules/sites_live.json` or `rules/sync_report.md` in feature PRs.** They are regenerated daily by `.github/workflows/sync-rules.yml` and auto-committed to `main` (`chore(rules): auto-sync live magnet rules [skip ci]`).
- Edit rules at their source of truth instead:
  - Bundled default rules: `app/src/main/assets/sites_default.json`
  - Domain publish-page discovery: `scripts/domain_sources.json`
  - Prowlarr public Cardigann sync & probing logic: `scripts/sync_rules.py` (add/update unit tests in `scripts/test_sync_rules.py`)
- **Rule ID ranges (see `SiteRuleRepository`):**
  - `10001–10099`: Bundled HTML sites in `sites_default.json`.
  - `10100–10199` (`BUILTIN_PUBLIC_MIN_ID = 10100`): Built-in public `JSON_API` / `RSS` sources auto-seeded for existing installs via `seedMissingPublicSources()`.
  - `10201+`: Prowlarr public Cardigann rules generated by `scripts/sync_rules.py`.
  - `20000+` (`CUSTOM_RULE_MIN_ID = 20000`): User-created custom rules (protected from subscription auto-deactivation).
  - Self-hosted `PROWLARR` and `TORZNAB` sources are also always protected from subscription deactivation and `resetToDefaults`.

## Versioning Policy

Maintain `defaultConfig.versionCode` (positive integer, `+1` per bump) and `defaultConfig.versionName` (SemVer `MAJOR.MINOR.PATCH`) in `app/build.gradle.kts`. After completing code changes, decide autonomously whether to bump the version without repeatedly asking:

- **No bump:** Docs/rules only (`AGENTS.md`, `.gitignore`), peripheral scripts or generated rule data (`scripts/`, `rules/`), comments/formatting, unit-test-only edits, or unfinalized exploratory changes.
- **`PATCH` (`x.y.Z` +1, `versionCode` +1):** Bug fixes, UI/motion/icon polish, bundled default site rule fixes, or performance/stability improvements.
- **`MINOR` (`x.Y.0` +1, `versionCode` +1):** New user-visible features, new data sources/parsers, or substantial UI/UX refactors.
- **`MAJOR` (`X.0.0` +1, `versionCode` +1):** Breaking data-schema/rule-format changes or major rewrites (confirm with the user first).
- **Execution rules:**
  - Batch consecutive tweaks within the same task into a single version bump to avoid skipping numbers.
  - Always update `versionCode` and `versionName` together, and briefly note the old → new version and reason in the final reply (leave unchanged when no bump is needed).

## Git, Security & Release Workflow

- **Branch + PR & human-triggered Git:**
  - Remote Agents must always work via a descriptive branch (`feat/...`, `fix/...`, `chore/...`, `docs/...`), run tests, and open a Pull Request—never push directly to `main`.
  - Local agents must only execute `git commit`, `git tag`, or `git push` when explicitly requested by the user.
- **Start-of-session sync & rebase awareness:** Both `sync-rules.yml` and remote PRs advance `origin/main` independently. Run `git fetch origin` and check `git status -sb` before starting feature work on `main`, and keep branches focused (rebased onto `origin/main` when needed) to avoid duplicate version numbers and diverged merges.
- **Secrets & pre-push hygiene:**
  - Never commit release keystores (`*.jks`, `*.keystore`), signing passwords, `local.properties`, private Prowlarr/Torznab URLs or API keys, or temporary captured `Cookie`, `cf_clearance`, `JSESSIONID`, or `Referer` headers containing sensitive search queries in site rule JSONs.
  - Store the release keystore outside the repository; inject it locally via ignored `local.properties` or environment variables (`RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`), and in CI via GitHub Repository Secrets.
  - Before every `git push`, inspect `git status` and the outgoing diff to ensure no sensitive files, session cookies, or machine-specific local paths are leaked.
- **Releases & Git Tag sync:**
  - Do not create or push `v*` tags unless explicitly requested—pushing a `v*` tag triggers `.github/workflows/release.yml` and publishes a GitHub Release.
  - When the user explicitly requests a release after bumping `versionName`, create an annotated tag `v<versionName>` matching `versionName` and push it (e.g. `git push origin main v<versionName>` when releasing from `main`, or push the tag after PR merge); `.github/workflows/release.yml` fails fast if the tag does not match `app/build.gradle.kts`'s `versionName`.
