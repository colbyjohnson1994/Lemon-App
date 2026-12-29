# LEMON Manuals — Android App

A native Android app (Kotlin + Jetpack Compose) for browsing and using the free
car service manuals at [lemon.cjdesign.page](https://lemon.cjdesign.page/)
(LEMON Manuals).

## Features

- **Browse** — navigate the site's full hierarchy (Make → Year → Model/trim →
  repair sections, diagrams, procedures) with **cascading Make / Year / Model /
  Engine dropdowns** (the same live-populated component the Garage editor
  uses, pre-filled from your current path), breadcrumbs, and a WebView viewer
  for content pages. Directory pages render as a **collapsible tree**: sections
  and model groups start collapsed and expand inline on demand (the whole
  subtree is parsed from the page, so expanding needs no extra requests)
  instead of dumping every nested link at once. Loading, error and empty
  states are handled; pages you've visited are cached on disk so they keep
  working offline (HTML, CSS, icons are served from cache by the WebView).
- **Garage** — save your vehicles (make, year, model/trim, engine notes, VIN
  notes), mark a primary vehicle, edit or remove them. Make, year, model and
  engine/trim are **dropdowns populated live from your LEMON instance** (no
  typing): year pages list models as groups with engine variants inside, and
  the selection mirrors that structure (pick the model, then its engine) so
  every choice says exactly what it selects. Each selection stores the exact
  site path, so the Garage card opens that vehicle's manual in one tap.
- **Bookmarks** — bookmark any page or section (wiring diagram, brake
  procedure, DTC list, …) with an optional label, note and vehicle
  association. A dedicated Bookmarks tab lets you filter by vehicle, search,
  open, edit and delete. Bookmarks persist across restarts (Room).
- **Search** — pick which shop manual to search with a vehicle dropdown
  (or search all makes / the manual you're browsing), breadth-limited and
  cancellable.
- **Settings** — point the app at any LEMON instance: the default public
  site or your own LEMON/CHARM website (URL stored in DataStore, with a
  connection test). All browsing, search, garage and caching follow the
  configured instance. Also shows the app version and an **App updates**
  section: newer versions published on GitHub Releases are detected
  automatically at launch (and on demand), downloaded with progress, and
  handed to the system installer — you confirm, it installs.
- **Theming** — Material 3 with dynamic colors on Android 12+, plus manual
  System/Light/Dark selection persisted with DataStore.

## Architecture

- **UI**: Jetpack Compose + Material 3, Navigation Compose (bottom nav tabs:
  Browse / Garage / Bookmarks / Search / Settings), ViewModels with `StateFlow` state.
- **Data**: Room (`vehicles`, `bookmarks` tables) + DataStore Preferences
  (theme mode, configured instance URL).
- **Network**: a small `HttpURLConnection`-based client with an on-disk page
  cache; Jsoup parses the site's directory pages into native lists. The
  WebView viewer serves cached subresources via `shouldInterceptRequest`.
- **Permissions**: `INTERNET` (fetch manual pages) and
  `REQUEST_INSTALL_PACKAGES` (offer GitHub Releases updates; the user still
  confirms every install in the system installer).

## Toolchain

Built against the current Android toolchain (December 2026):

| Tool | Version |
| --- | --- |
| Android Gradle Plugin | 9.5.3 (built-in Kotlin) |
| Kotlin (via Compose compiler plugin pin) | 2.5.0 |
| KSP (Room compiler) | 2.3.16 |
| Gradle | 9.9.4 |
| Compose BOM | 2026.12.00 |
| compileSdk / targetSdk | 37 (Android 17) |
| minSdk | 28 |

## Building

Requires the Android SDK (platform 37, build-tools 36+) and JDK 17+.

```powershell
# Debug build
.\gradlew.bat assembleDebug

# Release build (signed with debug keystore unless keystore.properties exists)
.\gradlew.bat assembleRelease
```

### Signed releases

1. `pwsh scripts/create-keystore.ps1` — generates `signing-release.jks` and
   writes `keystore.properties` (git-ignored).
2. Add the printed values as GitHub repo secrets
   (`ANDROID_SIGNING_KEYSTORE_BASE64`, `ANDROID_SIGNING_STORE_PASSWORD`,
   `ANDROID_SIGNING_KEY_ALIAS`, `ANDROID_SIGNING_KEY_PASSWORD`).

## Publishing a release

One-shot local publisher (builds signed artifacts, writes notes, tags, pushes
and uploads to the Releases tab):

```powershell
.\scripts\release.ps1 -Tag v1.0.5
```

The `.github/workflows/release.yml` workflow publishes to the repository's
**Releases** tab whenever a `v*` tag is pushed:

```powershell
# bump versionName/versionCode in app/build.gradle.kts first, then:
git tag v1.0.0
git push origin main --tags
```

The workflow builds a signed APK + AAB, generates release notes from the
commit log, creates the GitHub Release and uploads both assets. Both the
workflow and `scripts/release.ps1` verify the APK certificate after building
and refuse to publish a debug-signed artifact — Android refuses in-place
updates between differently signed APKs, so a mixed-signature release would
break the app's auto-update for existing installs.

To publish manually with the `gh` CLI instead:

```powershell
.\gradlew.bat assembleRelease bundleRelease
gh release create v1.0.0 app/build/outputs/apk/release/*.apk app/build/outputs/bundle/release/*.aab --notes-file notes.md
```

## Notes on the site

LEMON Manuals is a static directory-tree site. Directory pages list links in
a nested "split tree" layout; real pages use `<a href="...">`, while
`<a name="path/">` anchors are *virtual* JavaScript tree folders (fetching
them 404s). The parser uses virtual folders only as grouping context for the
real links nested inside them, so every listed item is a page that actually
exists. Breadcrumb parts that are in-page anchors (`#Section/`) are shown as
labels but not navigated. Pages with no links at all are treated as content
pages and shown in the WebView viewer.

On the generated make/year/model selection pages, headings ("Database:
CHARM" / "Database: LEMON") become visible section headers in the list, and
models with several engine variants get the model name prefixed to each
variant row — so every row says exactly what it selects.

The parser works on stock LEMON websites and on custom instances built from
lemon-website-source-code: the site generator's indexing/routing code is
identical between stock and typical forks (verified by diffing the
instance's git history against its initial commit), so URL structure is the
same; only cosmetic details like breadcrumb markup differ, and both shapes
are handled. Point the app at your instance in Settings.

## Verified on device

Tested on an emulator (Android 17 / API 37, medium-phone profile):

- Browse: cascading make/year/model/engine dropdowns (same component as
  Garage, pre-filled from the current path); GMC → 2005 verified on device —
  models render as collapsible rows (Canyon 2WD/4WD, Envoy 2WD/4WD, Jimmy…)
  and expanding a model reveals its engines inline; section pages like
  "Repair and Diagnosis" open collapsed, not fully expanded; breadcrumbs,
  loading/error/retry states, cached-copy notice.
- WebView viewer: renders original pages (branding, tables, diagrams) and
  serves subresources from cache.
- Garage: make/year/model dropdowns populated live from the instance
  (cascading fetches), save stores the exact site path, and the vehicle card
  opens its manual in one tap.
- Search: shop-manual vehicle dropdown; in-manual and global search.
- Settings: instance URL field, save, reset, and a connection test that
  loads the instance home page.
- Deep links (`lemonmanuals://...`); System/Light/Dark theming.
- Release pipeline: `v1.0.5` and later published to the Releases tab with
  signed APK + AAB; the tag workflow builds and signs in CI using repository
  secrets.

Known limitations: on the slow software-rendered test emulator, injected
touch events are sometimes dropped, which made some multi-field dialog
flows flaky to automate; the same flows use standard, exercised Compose
dialogs on real hardware.