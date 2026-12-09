<div align="center">

<img src="mochiku.png" width="128" height="128" alt="Mochiku Logo" />

# Mochiku (餅ク)
### Community Fork of Komikku — Taste-Matched Library Spotlight, Reader Passport, Creative Studios & Story Recap

[![License: Apache-2.0](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](/LICENSE)
[![Platform: Android](https://img.shields.io/badge/Platform-Android%208.0+-green.svg?logo=android)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.20-purple.svg?logo=kotlin)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4.svg?logo=jetpackcompose)](https://developer.android.com/jetpack/compose)
[![Latest Release](https://img.shields.io/github/v/release/sky4302/mochiku?label=Release)](https://github.com/sky4302/mochiku/releases/latest)

**Mochiku (餅ク)** is an honest, open-source community fork of [Komikku](https://github.com/komikku-app/komikku) (built upon TachiyomiSY and Mihon).

> [!IMPORTANT]
> **Honest Upstream Attribution & Code Provenance**  
> We want to be 100% transparent: **Mochiku is a fork of Komikku**. We did not build the core manga engine from scratch.  
> All underlying manga parsers, extension sandboxes, tracker synchronization (AniList/MAL), download managers, and reader rendering engines belong to the brilliant upstream developers and contributors of [Komikku](https://github.com/komikku-app/komikku), [TachiyomiSY](https://github.com/jobobby04/TachiyomiSY), and [Mihon](https://github.com/mihonapp/mihon).  
> Mochiku introduces features not found in standard Tachiyomi/Mihon/Komikku forks — led by a **taste-matched Library Spotlight engine**, **8-slide Story Recap**, **3D Reader Passport & Sticky Stamps**, **offline Panel Print & 3x3 Grid Studios**, a **re-read-aware Continue-Reading capsule**, a **Haze frosted-glass dock**, and a **pure OLED grouped-card aesthetic** inspired by [Mochy-Music](https://github.com/realidkroo/Mochy-Music).  
> Please star and support the upstream repository at **[github.com/komikku-app/komikku](https://github.com/komikku-app/komikku)**!

</div>

---

## What Makes Mochiku Unique *(Ranked by Originality)*

### 1. Taste-Matched Library Spotlight (`LibrarySpotlightEngine`)
*A discovery and curation engine inside your Library — unmatched in standard Tachiyomi/Mihon/Komikku forks.*
- **Hybrid Recency + Depth Taste Scoring**: Analyzes genres across your library using both recent reads (`lastRead`) and reading depth (`readCount`) to rank your top taste genres automatically — 100% on-device.
- **Two Discovery Modes (Off by Default in Settings -> Library)**:
  - **Extension Spotlight**: Pulls live **Taste-Matched Popular** or **Latest** feeds directly from your installed extensions into a 5-card horizontal **Hero Pager** and 6 **Picks**, complete with mood/genre override pills, quick-bar extension pins, and direct Browse jumping.
  - **Library Picks**: Surfaces unread or unfinished series already sitting in your library when offline or focusing on your backlog.
- **Tactile Interactions**: Long-press Spotlight cards for quick previews and manage source/feed preferences cleanly from **Settings -> Library**.

### 2. Interactive 8-Slide Story Recap & Vintage Thermal Receipt
*Your personal reading telemetry turned into an interactive animated rewind.*
- **Month / Year SQLite Engine (`MochikuRecapData`)**: Toggle between the current calendar month and full year inside **Statistics** to inspect live reading hours, chapter velocity, **24-hour Reading Tempo**, and your **Top 5** series.
- **8-Slide Fullscreen Story Rewind (`MochikuStoryRecap`)**: Staggered build-in animations across your overall Journey, real calendar Month Progress, 24h Reading Tempo & Top 5 spotlight, bleeding 12-tile cover collage, interactive **scratch-foil reveal**, stacked 2-tier milestone chapter count-up, sliding thermal receipt, and finale ID card.
- **Vintage Thermal Paper Receipt**: Serrated convenience-store receipt dialog summarizing top read titles, reading hours, and chapter totals.

### 3. On-Device Reader Identity: 3D Flip Passport Card & 8 Sticky Stamps
*Playful local identity and persistent milestones with zero accounts or telemetry.*
- **Offline Profile & Pull-Down Hero (`MochikuIdCard`)**: Set your display name, local avatar photo, and generated `PROFILE USR#<number>` ID during onboarding or anytime from the **More** header and **Statistics**.
- **3D Flip ID Card & Laser Barcode Scanner**: Tap your Passport Card to flip in 3D perspective between front Passport mini-stamps and a rear **Code128 barcode**; tapping the rear triggers an animated laser verification scan to launch Story Recap.
- **8 Sticky Passport Stamps**: Unlock ink-style badges (`First Page`, `100 Chapters`, `1000 Chapters`, `7-Day Streak`, `30-Day Streak`, `Night Owl`, `Marathon`, `Finisher`) with full-screen slam animations, progress detail sheets, and persistent unlock dates that survive history clears.

### 4. Built-In Creative Export Studios (`Panel Print`, `3x3 Grid` & `9:16 Share Cards`)
*Turn manga panels and reading stats into clean offline PNG exports without leaving the app.*
- **Reader Panel Print Studio (`PanelPrintDialog`)**: Open from reader page actions to frame, focal-zoom, and export crisp panels or windowed crops from tall webtoon pages.
- **Manga 3x3 Grid Maker (`MangaGridDialog`)**: Build and customize classic 3x3 cover collages straight from your library inside **Statistics** and export as a high-res PNG.
- **9:16 Story Share Cards & Privacy Masking (`MochikuExportHelper`)**: Render theme-adaptive **Thermal Receipt**, **Reader ID**, **Barcode**, **Passport Stamps**, and **Story** PNGs offline via `rememberGraphicsLayer`, with a one-tap *"Hide my name and titles"* toggle that redacts your name, photo, IDs, and manga titles.

### 5. Re-Read-Aware Continue-Reading Capsule
*Smart resume ergonomics that respect completed series.*
- **Floating Quick-Resume Capsule (`ContinueReadingBar`)**: Optional pill anchored above the navigation dock on Library, Updates, and Browse showing your latest cover, title, target chapter, and 1-indexed page (swipe to dismiss per session via **Settings -> Appearance -> Show Continue-Reading bar**).
- **Non-Destructive Re-Read Sessions**: Active re-read sessions are tracked in `HistoryPreferences`, letting you jump straight back to your mid-chapter page and auto-advance `Ch. N+1 · Page 1` when re-reading finished manga — without erasing existing read checkmarks.

### 6. Frosted Glass Dual-Capsule Dock (`Haze` Blur & Slide Gesture)
*Gesture-driven bottom navigation built for one-handed OLED ergonomics.*
- **Matte Glass Floating Dock (`MochikuCapsuleBottomBar`)**: Replaces the standard docked bottom bar with a floating pill blurred via **Haze** over full-bleed scrolling lists, featuring continuous horizontal slide-to-switch gestures across tabs, a spring-animated active pill (`MochikuCapsuleTabRow`), and subtle haptic feedback.

### 7. Mochy Pure OLED Palette & Grouped Card Design System
*Cohesive visual craft adapted cleanly to any Material theme.*
- **Mochy Pure OLED & Light Schemes (`MochikuColorScheme`)**: Pure `#000000` canvas with neutral `#101012` / `#18181A` surfaces, an adaptive light theme, **Slate Ink (`#465872`)** notification accents, and squircle Mochiku launcher/notification icons.
- **Dynamic Theme Adaptation & Grouped Cards (`MochikuCards`)**: Every custom Mochiku overlay adapts cleanly across light, OLED dark, and Monet/Material You palettes, paired with rounded grouped-card containers and subtle internal dividers across **More**, **Settings**, **Sub-Settings**, **About**, **Manga Details**, **Updates**, **History**, **Browse**, **Downloads**, and **Library Update Errors**.

### 8. Upstream Stability, Optimized Release Pipeline & Core Preservation (`v1.15.0`–`v1.15.1`)
- **Upstream Fixes & Hardening**: Self-healing `ChapterCache`, `0` reader-thread loading & instant-retry image redownloads, Android 8 `0%` library update unblock (`TransactionTooLargeException`), custom cover preservation, WebView renderer/Cloudflare/Samsung/Android TV crash guards, Sync merge fixes (`48.sqm`), and updated `extensions-lib 1.6` source compatibility.
- **Optimized Builds & In-App Updater**: Built with R8 shrinking, Baseline Profiles, a permanent signing key for in-place upgrades, and an unconditional in-app self-updater targeting `sky4302/mochiku` GitHub Releases.
- **100% of Komikku & Mihon's Core Engine**: Preserves full extension compatibility, custom categories, Paged/Webtoon/Dual-Page reader modes, two-way tracker sync (AniList, MAL, Kitsu, Shikimori, etc.), local `.tachibk` backups, WebDAV sync, and SyncYomi.

---

## Downloads

Pre-built signed APKs are published on [**GitHub Releases**](https://github.com/sky4302/mochiku/releases/latest):

- **`Mochiku-Universal.apk`** — Works on all Android devices (recommended if unsure)
- **`Mochiku-arm64-v8a.apk`** — Modern 64-bit Android phones
- **`Mochiku-armeabi-v7a.apk`** — Older 32-bit Android devices
- **`Mochiku-x86_64.apk`** — PC emulators / WSA / Chromebooks

---

## Project Architecture

Mochiku preserves Komikku's multi-module Android Clean Architecture while cleanly scoping custom features:

```text
├── app/                                      # Android application & Jetpack Compose UI
│   └── src/main/java/eu/kanade/
│       ├── presentation/
│       │   ├── components/                   # MochikuCards (grouped/pill/dock), MochikuExportHelper
│       │   ├── home/                         # Floating ContinueReadingBar capsule
│       │   ├── library/                      # LibrarySpotlightSettings & spotlight header UI
│       │   ├── more/
│       │   │   ├── onboarding/               # ProfileStep onboarding setup
│       │   │   ├── profile/                  # MochikuIdCard, StoryRecap, ProfileHeader/Store, RecapData
│       │   │   └── stats/components/         # RecapSection, PassportStampsSection, MangaGrid, ShareCards
│       │   ├── reader/print/                 # PanelPrintDialog & PanelPrintModels studio
│       │   └── theme/colorscheme/            # MochikuColorScheme (Mochy OLED & adaptive light)
│       └── tachiyomi/ui/
│           ├── home/                         # HomeScreen + Haze frosted MochikuCapsuleBottomBar
│           └── library/                      # LibrarySpotlightEngine & LibraryScreenModel
├── core/                                     # Core utilities and archive handling
├── data/                                     # SQLDelight database and repositories (getAllHistory)
├── domain/                                   # Domain models & interactors (GetContinueReading, GetPassportStamps)
├── source-api/                               # Manga source and extension interfaces
├── source-local/                             # Local manga file reader
├── i18n/ & i18n-kmk/                         # Multilingual strings and custom Mochiku/Komikku strings (KMR)
└── build.gradle.kts                          # Gradle multi-project build configuration
```

---

## Building From Source

### Prerequisites
- Android Studio Ladybug / Meerkat or higher
- JDK 21 (recommended for CI parity and full app JVM tests; bytecode targets Java 17)
- Android SDK Platform 36 (minimum SDK 26 / Android 8.0+)

### Build Commands
```bash
# Clone the repository
git clone https://github.com/sky4302/mochiku.git
cd mochiku

# Build debug APK
./gradlew assembleDebug

# Build release APK
./gradlew assembleRelease

# Run domain tests and formatting checks
./gradlew spotlessCheck :domain:testReleaseUnitTest
```

The compiled APKs will be located in `app/build/outputs/apk/`.

*(Optional: If you want Google Drive Sync OAuth enabled in your own build, follow [CONTRIBUTING.md](CONTRIBUTING.md) to place your `client_secrets.json` in `app/src/main/assets/` or provide `GOOGLE_CLIENT_SECRETS_JSON` in GitHub Actions Secrets.)*

---

## License

Mochiku is licensed under the [Apache License 2.0](LICENSE) honoring the upstream licenses of Komikku, TachiyomiSY, and Mihon.
