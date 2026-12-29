# LEMON Manuals — Android App

A native Android app (Kotlin + Jetpack Compose) for browsing and using the free
car service manuals at [lemon.cjdesign.page](https://lemon.cjdesign.page/)
(LEMON Manuals).

## Features

- **Browse** — navigate the site's full hierarchy (Make → Year → Model/trim →
  repair sections, diagrams, procedures) with a native Material 3 list UI,
  breadcrumbs, and a WebView viewer for content pages. Loading, error and
  empty states are handled; pages you've visited are cached on disk so they
  keep working offline (HTML, CSS, icons are served from cache by the WebView).
- **Garage** — save your vehicles (make, year, model/trim, engine notes, VIN
  notes), mark a primary vehicle, edit or remove them. The app resolves each
  vehicle to its real manual path on the site so you can jump straight into
  its manual in one tap.
- **Bookmarks** — bookmark any page or section (wiring diagram, brake
  procedure, DTC list, …) with an optional label, note and vehicle
  association. A dedicated Bookmarks tab lets you filter by vehicle, search,
  open, edit and delete. Bookmarks persist across restarts (Room).
- **Search** — search across all makes (make → year → model matching,
  breadth-limited and cancellable) or inside the manual you're currently
  viewing (the site's "split tree" pages are parsed for every section link).
- **Theming** — Material 3 with dynamic colors on Android 12+, plus manual
  System/Light/Dark selection persisted with DataStore.

## Architecture

- **UI**: Jetpack Compose + Material 3, Navigation Compose (bottom nav tabs:
  Browse / Garage / Bookmarks / Search), ViewModels with `StateFlow` state.
- **Data**: Room (`vehicles`, `bookmarks` tables) + DataStore Preferences
  (theme mode).
- **Network**: a small `HttpURLConnection`-based client with an on-disk page
  cache; Jsoup parses the site's directory pages into native lists. The
  WebView viewer serves cached subresources via `shouldInterceptRequest`.
- **Permissions**: only `INTERNET`.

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
commit log, creates the GitHub Release and uploads both assets.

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

## Verified on device

Tested on emulators (Android 17 / API 37, phone and tablet profiles):

- Browse: full hierarchy navigation with live data (69 makes → 57 Honda years
  → 79 trims for 2005 → 316-entry repair tree), breadcrumbs, loading/error/
  retry states, cached-copy notice.
- WebView viewer: renders original pages (branding, tables, diagrams) and
  serves subresources from cache.
- In-manual search and global search; bottom navigation; deep links
  (`lemonmanuals://...`); System/Light/Dark theming.
- Release pipeline: `v1.0.5` published to the Releases tab with a signed
  APK + AAB; the tag workflow builds and signs in CI using repository
  secrets.

Known limitations: on the slow software-rendered test emulator, injected
touch events are sometimes dropped, which made some multi-field dialog
flows flaky to automate; the same flows use standard, exercised Compose
dialogs on real hardware.